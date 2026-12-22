// Verified-account pairing API. Disabled by default; explicit rollout mode required. No Firebase token signing.
import { createSession,readSession,approveSession } from './session.mjs';
import { reserveCode,resolveCode,cleanupCodes } from './short-code.mjs';
import { exchangeApprovedPairing,authenticateTv,logoutTv,unlinkAllTv } from './tv-account-session.mjs';
import { verifyMobileAccount } from './firebase-identity.mjs';
import { excludedUids } from './pairing-admin-policy.mjs';
import { handleEmailOtp, otpConfigured } from './email-otp-worker.mjs';
import { mobileDeviceRoute, safeDeviceName } from './mobile-device-limits.mjs';

const headers={'Cache-Control':'no-store','X-Content-Type-Options':'nosniff'};
const json=(data,status=200)=>Response.json(data,{status,headers});
const reject=(status)=>json({error:status===429?'Try later':status===503?'Unavailable':'Request not accepted'},status);
const id=v=>typeof v==='string'&&/^[a-f0-9]{64}$/.test(v);
const list=v=>typeof v==='string'?v.split(',').map(s=>s.trim()).filter(Boolean):[];
const bearer=req=>/^Bearer ([^\s]+)$/.exec(req.headers.get('Authorization')||'')?.[1]||'';
const ready=env=>env.FIREBASE_PROJECT_ID==='cineflix-c8515'&&
  !!env.FIREBASE_API_KEY&&id(env.PAIRING_CODE_KEY)&&excludedUids(env).length>0&&
  (env.PAIRING_MODE==='public-verified'||
    (env.PAIRING_MODE==='isolated-test'&&list(env.PAIRING_TEST_UIDS).length>0&&
      list(env.PAIRING_TEST_UIDS).every(x=>!excludedUids(env).includes(x))));
const eligible=(env,uid)=>typeof uid==='string'&&uid.length>0&&uid.length<=128&&
  excludedUids(env).length>0&&!excludedUids(env).includes(uid)&&
  (env.PAIRING_MODE==='public-verified'||
    (env.PAIRING_MODE==='isolated-test'&&list(env.PAIRING_TEST_UIDS).includes(uid)));
const routes=new Set(['/v1/pair/start','/v1/pair/resolve','/v1/pair/approve','/v1/pair/status','/v1/pair/exchange','/v1/tv/me','/v1/tv/logout','/v1/mobile/unlink-all','/v1/mobile/devices','/v1/mobile/unlink']);
async function body(req){
  if(!/^application\/json(?:\s*;|$)/i.test(req.headers.get('Content-Type')||''))return null;
  if(Number(req.headers.get('Content-Length')||0)>2048||!req.body)return null;
  const reader=req.body.getReader();const chunks=[];let total=0;
  try{
    while(true){const {done,value}=await reader.read();if(done)break;total+=value.byteLength;if(total>2048){await reader.cancel();return null}chunks.push(value)}
    const bytes=new Uint8Array(total);let at=0;for(const c of chunks){bytes.set(c,at);at+=c.length}
    const x=JSON.parse(new TextDecoder('utf-8',{fatal:true}).decode(bytes));
    return x&&typeof x==='object'&&!Array.isArray(x)?x:null;
  }catch{return null}finally{reader.releaseLock()}
}
async function rate(db,bucket,max,now){
  const window=Math.floor(now/300000)*300000;
  const row=await db.prepare(`INSERT INTO tv_code_attempts(bucket,window_start,attempts) VALUES(?,?,1)
    ON CONFLICT(bucket) DO UPDATE SET window_start=excluded.window_start,
    attempts=CASE WHEN tv_code_attempts.window_start=excluded.window_start THEN tv_code_attempts.attempts+1 ELSE 1 END
    WHERE tv_code_attempts.window_start<excluded.window_start OR
    (tv_code_attempts.window_start=excluded.window_start AND tv_code_attempts.attempts<?)
    RETURNING attempts`).bind(bucket,window,max).first();
  return !!row;
}
async function ipBucket(req,path){
  const ip=req.headers.get('CF-Connecting-IP');
  if(!ip||ip.length>64)return null;
  const digest=await crypto.subtle.digest('SHA-256',new TextEncoder().encode(ip));
  return 'route:'+path+':'+Array.from(new Uint8Array(digest),x=>x.toString(16).padStart(2,'0')).join('');
}
async function pending(db,selection,uid,key,now){
  if(selection.method==='code')return resolveCode(db,selection.code,uid,key,now);
  if(selection.method==='qr'&&id(selection.sessionId)){
    const row=await db.prepare("SELECT session_id,expires_at FROM tv_login_sessions WHERE session_id=? AND status='pending' AND expires_at>?").bind(selection.sessionId,now).first();
    return row?{sessionId:row.session_id,expiresAt:row.expires_at}:null;
  }
  return null;
}
// The verifier injection is for isolated unit tests. The deployed default always
// invokes the actual Firebase verifier, never a caller-supplied identity.
export function makeWorker(verify=verifyMobileAccount,clock=Date.now){
 return {
  async fetch(req,env){
   const path=new URL(req.url).pathname;
   try{
    if(req.method==='GET'&&(path==='/'||path==='/health')){
      await env.DB.batch([
        env.DB.prepare('SELECT session_id,tv_token_hash FROM tv_login_sessions LIMIT 0'),
        env.DB.prepare('SELECT code_hash FROM tv_pairing_codes LIMIT 0'),
        env.DB.prepare('SELECT bucket FROM tv_code_attempts LIMIT 0')
      ]);
      return json({service:'CineFlix Auth',database:'Connected',schema:'Ready',qrLogin:ready(env)?(env.PAIRING_MODE==='public-verified'?'Public verified accounts configured':'Isolated test configured'):'Disabled'});
    }
    if(req.method==='POST'&&(path==='/v1/email-otp/request'||path==='/v1/email-otp/verify')){
      let stage='configuration';
      try{
        if(!otpConfigured(env)){console.warn('CineFlix OTP: configuration_not_ready');return reject(503);}
        stage='route_rate';
        const now=clock(),ip=await ipBucket(req,path),db=env.DB;
        if(!ip)return reject(403);
        if(!await rate(db,ip,10,now)||!await rate(db,'otp-global:'+path,100,now))return reject(429);
        stage='request_body';
        const x=await body(req);if(!x)return reject(400);
        stage='otp_handler';
        return await handleEmailOtp(env,path,bearer(req),x,
          uid=>rate(db,'otp-account:'+path+':'+uid,10,now),now);
      }catch{console.warn('CineFlix OTP: '+stage+'_failed');return reject(503);}
    }
    if(req.method==='POST'&&['/v1/mobile/session/claim','/v1/mobile/session/release','/v1/mobile/session/list','/v1/mobile/session/revoke'].includes(path)){
      if(!ready(env)||env.DEVICE_LIMITS_MODE!=='staging-enabled')return reject(503);
      const db=env.DB,now=clock(),ip=await ipBucket(req,path);
      if(!ip||!await rate(db,ip,300,now))return reject(429);
      const token=bearer(req);
      if(!token||token.length>8192)return reject(401);
      const account=await verify(token,env);
      if(!account||!eligible(env,account.uid))return reject(403);
      if(!await rate(db,'mobile-session:'+path+':'+account.uid,30,now))return reject(429);
      const x=await body(req);if(!x)return reject(400);
      return await mobileDeviceRoute(db,path,account.uid,x,now,json);
    }
    if(req.method!=='POST'||!routes.has(path))return reject(404);
    if(!ready(env))return reject(503);
    const db=env.DB,now=clock(),ip=await ipBucket(req,path);
    if(!ip)return reject(403);
    const limit=path==='/v1/pair/start'?4:path==='/v1/pair/status'?100:12;
    if(!await rate(db,ip,limit,now)||!await rate(db,'route-global:'+path,limit*10,now))return reject(429);
    const x=await body(req);if(!x)return reject(400);
    if(path==='/v1/pair/start'){
      await cleanupCodes(db,now);
      const s=await createSession(db,now,safeDeviceName(x.deviceName,'Android TV'));
      const c=await reserveCode(db,s.sessionId,env.PAIRING_CODE_KEY,now);
      return c?json({...s,code:c.code}):reject(503);
    }
    if(path==='/v1/pair/status'){
      const s=await readSession(db,x.sessionId,x.deviceSecret,now);
      return s?json(s):reject(404);
    }
    if(path==='/v1/pair/exchange'){
      const s=await exchangeApprovedPairing(db,x.sessionId,x.deviceSecret,now);
      return s?json(s):reject(403);
    }
    if(path==='/v1/tv/me'||path==='/v1/tv/logout'){
      const token=bearer(req);
      if(path.endsWith('/logout'))return await logoutTv(db,token,now)?json({loggedOut:true}):reject(401);
      const s=await authenticateTv(db,token,now);
      return s&&eligible(env,s.uid)?
        json({linked:true,expiresAt:s.expiresAt}):reject(401);
    }
    const token=bearer(req);
    if(!token||token.length>8192)return reject(401);
    const account=await verify(token,env);
    if(!account||!eligible(env,account.uid))return reject(403);
    if(!await rate(db,'route-account:'+path+':'+account.uid,5,now))return reject(429);
    if(path==='/v1/mobile/devices'){
      const rows=await db.prepare("SELECT session_id, consumed_at, tv_expires_at, device_name FROM tv_login_sessions WHERE approved_uid=? AND status='consumed' AND tv_token_hash IS NOT NULL AND tv_revoked_at IS NULL AND tv_expires_at>? ORDER BY consumed_at DESC LIMIT 50").bind(account.uid,now).all();
      const count=await db.prepare("SELECT COUNT(*) AS total FROM tv_login_sessions WHERE approved_uid=? AND status='consumed' AND tv_token_hash IS NOT NULL AND tv_revoked_at IS NULL AND tv_expires_at>?").bind(account.uid,now).first();
      return json({count:count.total,devices:rows.results.map(row=>({deviceId:row.session_id,linkedAt:row.consumed_at,expiresAt:row.tv_expires_at,deviceName:row.device_name||'Android TV'}))});
    }
    if(path==='/v1/mobile/unlink'){
      if(x.confirm!==true||!id(x.deviceId))return reject(400);
      const r=await db.prepare("UPDATE tv_login_sessions SET tv_revoked_at=? WHERE session_id=? AND approved_uid=? AND status='consumed' AND tv_token_hash IS NOT NULL AND tv_revoked_at IS NULL AND tv_expires_at>?").bind(now,x.deviceId,account.uid,now).run();
      return r.meta.changes===1?json({revoked:true}):reject(404);
    }
    if(path==='/v1/mobile/unlink-all'){
      if(x.confirm!==true)return reject(400);
      return json({revoked:await unlinkAllTv(db,account.uid,now)});
    }
    if(path==='/v1/pair/approve'&&(x.confirm!==true||!id(x.confirmedSessionId)))return reject(400);
    const s=await pending(db,x,account.uid,env.PAIRING_CODE_KEY,now);
    if(!s)return reject(404);
    if(path==='/v1/pair/resolve'){
      const info=await db.prepare('SELECT device_name FROM tv_login_sessions WHERE session_id=?').bind(s.sessionId).first();
      return json({...s,deviceName:info?.device_name||'Android TV'});
    }
    if(s.sessionId!==x.confirmedSessionId)return reject(403);
    const existing=await db.prepare("SELECT 1 AS active FROM tv_login_sessions WHERE approved_uid=? AND status='consumed' AND tv_token_hash IS NOT NULL AND tv_revoked_at IS NULL AND tv_expires_at>? LIMIT 1").bind(account.uid,now).first();
    if(existing)return json({error:'TV_LIMIT_REACHED'},409);
    return await approveSession(db,s.sessionId,account.uid,now)?json({approved:true}):reject(409);
   }catch{return reject(503)}
  }
 };
}
export default makeWorker();
