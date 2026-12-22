package com.simple.cineflix

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Bundle
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.widget.*
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.*
import org.json.JSONObject
import java.util.Locale

/** QR/code pairing for the configured CineFlix backend. */
class TvPairingPreviewActivity : Activity() {
    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.Main)
    private var job:Job?=null
    private var verifiedSession=false
    private var navigating=false
    private lateinit var image:ImageView
    private lateinit var code:TextView
    private lateinit var reference:TextView
    private lateinit var status:TextView
    private lateinit var refresh:TextView
    private lateinit var logout:TextView
    private lateinit var enter:TextView
    private lateinit var pairingScreen:ScrollView
    private lateinit var checkingScreen:LinearLayout
    private lateinit var checkingStatus:TextView
    private lateinit var checkingRetry:TextView
    private val entry get()=intent.getBooleanExtra("pairing_entry",false)
    private val ui=CineflixUi
    private fun dp(n:Int)=ui.dp(this,n)
    override fun onCreate(state:Bundle?) {
        super.onCreate(state)
        if(!BuildConfig.TV_PAIRING_PREVIEW){finish();return}

        val compact = resources.configuration.screenHeightDp < 430 || resources.configuration.screenWidthDp < 720
        val narrow = resources.configuration.screenWidthDp < 570
        val margin = if(narrow) 14 else if(compact) 20 else 36
        val spacing = if(compact) 10 else 18
        val muted = 0xFFB0ADB3.toInt()
        val accent = 0xFFE50914.toInt()
        fun panel(fill:Int, radius:Int, stroke:Int = Color.TRANSPARENT) =
            android.graphics.drawable.GradientDrawable().apply {
                setColor(fill)
                cornerRadius=dp(radius).toFloat()
                if(stroke!=Color.TRANSPARENT)setStroke(dp(1),stroke)
            }
        fun label(value:String,size:Int,color:Int=Color.WHITE,bold:Boolean=false)=
            ui.label(this,value,size,color,bold)
        fun addLine(parent:LinearLayout,view:TextView,top:Int=0) {
            parent.addView(view,LinearLayout.LayoutParams(-1,-2).apply{topMargin=dp(top)})
        }

        val scroll=ScrollView(this).apply {
            isFillViewport=true
            isVerticalScrollBarEnabled=false
            overScrollMode=View.OVER_SCROLL_NEVER
            background=android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
                intArrayOf(0xFF1A0B10.toInt(),0xFF080809.toInt(),0xFF101014.toInt()))
        }
        val root=ui.column(this).apply {
            gravity=Gravity.CENTER_VERTICAL
            setPadding(dp(margin),dp(if(compact) 14 else 24),dp(margin),dp(if(compact) 14 else 24))
        }
        scroll.addView(root,android.widget.FrameLayout.LayoutParams(-1,-2))

        val header=LinearLayout(this).apply{gravity=Gravity.CENTER_VERTICAL}
        val logo=label("▶",if(compact) 19 else 23,Color.WHITE,true).apply {
            gravity=Gravity.CENTER
            background=panel(accent,9)
            importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        header.addView(logo,LinearLayout.LayoutParams(dp(if(compact) 33 else 40),dp(if(compact) 33 else 40)))
        val brand=label("CineFlix",if(compact) 23 else 29,Color.WHITE,true).apply {
            text=android.text.SpannableString("CineFlix").apply {
                setSpan(android.text.style.ForegroundColorSpan(accent),4,8,0)
            }
        }
        header.addView(brand,LinearLayout.LayoutParams(-2,-2).apply{leftMargin=dp(9)})
        header.addView(View(this),LinearLayout.LayoutParams(0,1,1f))
        val deviceName = listOf(android.os.Build.BRAND, android.os.Build.MODEL).filter { it.isNotBlank() }.distinct().joinToString(" ").take(80).ifBlank { "Android TV" }
        header.addView(label(deviceName,if(compact) 10 else 12,muted,true).apply {
            maxLines=1
            ellipsize=android.text.TextUtils.TruncateAt.END
            letterSpacing=0.12f
        })
        root.addView(header,LinearLayout.LayoutParams(-1,-2))

        val body=LinearLayout(this).apply {
            orientation=LinearLayout.HORIZONTAL
            gravity=Gravity.CENTER_VERTICAL
        }
        val intro=ui.column(this).apply {
            setPadding(0,0,dp(if(narrow) 8 else spacing),0)
        }
        addLine(intro,label("LINK YOUR DEVICE",if(compact) 10 else 12,0xFFFF6973.toInt(),true).apply {
            letterSpacing=0.10f
        })
        addLine(intro,label("Sign in with\nyour phone",if(narrow) 23 else if(compact) 29 else 38,Color.WHITE,true),8)
        addLine(intro,label("Use your CineFlix mobile app to connect this TV.",if(compact) 12 else 15,muted),8)
        fun step(number:String,description:String) {
            val line=LinearLayout(this).apply{gravity=Gravity.CENTER_VERTICAL}
            line.addView(label(number,if(compact) 11 else 13,Color.WHITE,true).apply{
                gravity=Gravity.CENTER
                background=panel(0xFF29171D.toInt(),7,0xFF54232E.toInt())
            },LinearLayout.LayoutParams(dp(if(compact) 23 else 28),dp(if(compact) 23 else 28)))
            line.addView(label(description,if(narrow) 11 else if(compact) 12 else 15,0xFFE3E0E4.toInt()),LinearLayout.LayoutParams(0,-2,1f).apply{leftMargin=dp(9)})
            intro.addView(line,LinearLayout.LayoutParams(-1,-2).apply{topMargin=dp(if(compact) 7 else 11)})
        }
        step("1","Open CineFlix on your phone")
        step("2","Profile → TV devices")
        step("3","Scan QR or enter the 6-digit code")
        body.addView(intro,LinearLayout.LayoutParams(0,-2,0.9f))

        val card=ui.column(this).apply {
            background=panel(0xFF141417.toInt(),if(compact) 15 else 21,0xFF353238.toInt())
            setPadding(dp(if(compact) 10 else 20),dp(if(compact) 11 else 20),dp(if(compact) 10 else 20),dp(if(compact) 11 else 20))
        }
        addLine(card,label("Connect your TV",if(compact) 16 else 21,Color.WHITE,true))
        addLine(card,label("Scan QR or enter the 6-digit one-time code",if(compact) 11 else 13,muted),4)
        val pairingRow=LinearLayout(this).apply{gravity=Gravity.CENTER_VERTICAL}
        val qrSize=if(narrow) 94 else if(compact) 124 else 182
        image=ImageView(this).apply{
            scaleType=ImageView.ScaleType.FIT_CENTER
            contentDescription="TV sign-in QR"
            background=panel(Color.WHITE,10)
            setPadding(dp(5),dp(5),dp(5),dp(5))
        }
        pairingRow.addView(image,LinearLayout.LayoutParams(dp(qrSize),dp(qrSize)))
        val info=ui.column(this).apply{setPadding(dp(if(narrow) 8 else 13),0,0,0)}
        addLine(info,label("SIGN-IN CODE",if(compact) 9 else 11,muted,true).apply{letterSpacing=0.07f})
        code=label("— — — — — —",if(narrow) 17 else if(compact) 24 else 33,Color.WHITE,true).apply {
            typeface=android.graphics.Typeface.MONOSPACE
            gravity=Gravity.CENTER
            setSingleLine(true)
            setPadding(dp(3),dp(if(compact) 7 else 10),dp(3),dp(if(compact) 7 else 10))
            background=panel(0xFF09090B.toInt(),8,0xFF3D3940.toInt())
        }
        addLine(info,code,6)
        reference=label("",if(compact) 10 else 12,muted,true)
        addLine(info,reference,6)
        pairingRow.addView(info,LinearLayout.LayoutParams(0,-2,1f))
        card.addView(pairingRow,LinearLayout.LayoutParams(-1,-2).apply{topMargin=dp(if(compact) 10 else 16)})
        addLine(card,label("Approve only if the reference on your phone matches this TV.",if(compact) 10 else 12,muted),if(compact) 8 else 13)
        body.addView(card,LinearLayout.LayoutParams(0,-2,1.3f).apply{leftMargin=dp(if(narrow) 4 else spacing)})
        root.addView(body,LinearLayout.LayoutParams(-1,-2).apply{topMargin=dp(if(compact) 13 else 28)})

        val footer=LinearLayout(this).apply{
            orientation=LinearLayout.HORIZONTAL
            gravity=Gravity.CENTER_VERTICAL
            background=panel(0xFF101014.toInt(),12,0xFF29282D.toInt())
            setPadding(dp(12),dp(7),dp(8),dp(7))
        }
        status=label("Connecting…",if(compact) 12 else 14,Color.WHITE,true).apply{
            accessibilityLiveRegion=View.ACCESSIBILITY_LIVE_REGION_NONE
        }
        footer.addView(status,LinearLayout.LayoutParams(0,-2,1f))
        val buttons=LinearLayout(this).apply{gravity=Gravity.END or Gravity.CENTER_VERTICAL}
        fun button(label:String,color:Int,click:()->Unit):TextView =
            ui.action(this,label,color,click).apply {
                id=View.generateViewId();isFocusable=true;isClickable=true
                textSize=if(compact) 12f else 15f
                setTextColor(if(color==Color.WHITE) Color.BLACK else Color.WHITE)
                background=android.graphics.drawable.StateListDrawable().apply {
                    addState(intArrayOf(android.R.attr.state_focused),android.graphics.drawable.GradientDrawable().apply {
                        setColor(color);cornerRadius=dp(8).toFloat()
                        setStroke(dp(2),if(color==Color.WHITE) accent else Color.WHITE)
                    })
                    addState(intArrayOf(),panel(color,8))
                }
                setOnFocusChangeListener { v,focused ->
                    v.animate().cancel()
                    v.animate().scaleX(if(focused) 1.035f else 1f).scaleY(if(focused) 1.035f else 1f)
                        .setDuration(130L).start()
                }
                buttons.addView(this,LinearLayout.LayoutParams(-2,dp(if(compact) 36 else 44)).apply{leftMargin=dp(6)})
                minWidth=dp(if(compact) 88 else 125)
            }
        refresh=button("New code / Retry",Color.WHITE){begin()}
        enter=button("Continue",Color.WHITE){openProfiles()}
        logout=button("Sign out",0xFF28272D.toInt()){signOut()}
        enter.visibility=View.GONE;logout.visibility=View.GONE
        footer.addView(buttons,LinearLayout.LayoutParams(-2,-2))
        root.addView(footer,LinearLayout.LayoutParams(-1,-2).apply{topMargin=dp(if(compact) 10 else 19)})
        pairingScreen=scroll
        checkingStatus=label("Checking your TV session…",16)
        checkingRetry=label("Retry",16,Color.BLACK,true).apply {
            gravity=Gravity.CENTER;isFocusable=true;isClickable=true
            background=android.graphics.drawable.StateListDrawable().apply {
                addState(intArrayOf(android.R.attr.state_focused),panel(Color.WHITE,8,accent))
                addState(intArrayOf(),panel(Color.WHITE,8))
            }
            setOnClickListener { begin() }
            visibility=View.GONE
        }
        checkingScreen=ui.column(this).apply {
            gravity=Gravity.CENTER;setBackgroundColor(Color.BLACK)
            addView(label("CINEFLIX",32,accent,true))
            addView(checkingStatus,LinearLayout.LayoutParams(-2,-2).apply{topMargin=dp(18)})
            addView(checkingRetry,LinearLayout.LayoutParams(dp(150),dp(44)).apply{topMargin=dp(18)})
        }
        setContentView(FrameLayout(this).apply {
            addView(pairingScreen,FrameLayout.LayoutParams(-1,-1))
            addView(checkingScreen,FrameLayout.LayoutParams(-1,-1))
        })
        showSessionCheck(entry && TvLinkedSession.read(this)!=null)
    }
    override fun onStart(){super.onStart();if(::status.isInitialized)begin()}
    override fun onStop(){verifiedSession=false;job?.cancel();job=null;super.onStop()}
    override fun onDestroy(){scope.cancel();super.onDestroy()}
    private fun showSessionCheck(checking:Boolean){
        pairingScreen.visibility=if(checking)View.GONE else View.VISIBLE
        checkingScreen.visibility=if(checking)View.VISIBLE else View.GONE
        if(checking){checkingStatus.text="Checking your TV session…";checkingRetry.visibility=View.GONE}
        else refresh.requestFocus()
    }
    private fun clearCode(){image.setImageDrawable(null);code.text="— — — — — —";reference.text=""}
    private fun begin(){
        if(job?.isActive==true||navigating)return
        verifiedSession=false
        clearCode();enter.visibility=View.GONE;logout.visibility=View.GONE;refresh.visibility=View.VISIBLE
        job=scope.launch {
            try{
                status.text="Connecting…"
                val saved=TvLinkedSession.read(this@TvPairingPreviewActivity)
                showSessionCheck(entry && saved!=null)
                if(saved!=null){
                    val r=TvPairingHttp.post("/v1/tv/me",token=saved)
                    if(r.status==200&&r.data.optBoolean("linked")){linked();return@launch}
                    if(r.status==401){TvLinkedSession.clear(this@TvPairingPreviewActivity);showSessionCheck(false)}
                    else {status.text=TvPairingHttp.message(r.status);return@launch}
                }
                if(android.os.Build.VERSION.SDK_INT<24){status.text="TV pairing requires Android 7 or later.";return@launch}
                val r=TvPairingHttp.post("/v1/pair/start", JSONObject().put("deviceName", listOf(android.os.Build.BRAND, android.os.Build.MODEL).filter { it.isNotBlank() }.distinct().joinToString(" ").take(80)))
                if(r.status!=200){status.text="Generate code: "+TvPairingHttp.message(r.status);return@launch}
                val id=r.data.optString("sessionId");val secret=r.data.optString("deviceSecret");val digits=r.data.optString("code")
                if(!TvPairingHttp.validId(id)||!TvPairingHttp.validId(secret)||!digits.matches(Regex("[0-9]{6}")))error("Invalid pairing")
                val remaining=(r.data.optLong("expiresAt")-System.currentTimeMillis()).coerceIn(0L,300000L)
                if(remaining<=0){status.text="Code expired. Check TV date and time.";return@launch}
                val deadline=SystemClock.elapsedRealtime()+remaining
                val size=360
                val matrix=QRCodeWriter().encode("cineflix-tv-pair:"+id,BarcodeFormat.QR_CODE,size,size)
                val pixels=IntArray(size*size){i->if(matrix[i%size,i/size])Color.BLACK else Color.WHITE}
                image.setImageBitmap(Bitmap.createBitmap(pixels,size,size,Bitmap.Config.ARGB_8888))
                code.text=digits.take(3)+" "+digits.takeLast(3)
                reference.text="TV reference: "+id.takeLast(8).uppercase(Locale.US)
                refresh.visibility=View.GONE
                val device=JSONObject().put("sessionId",id).put("deviceSecret",secret)
                var nextPoll=0L
                while(SystemClock.elapsedRealtime()<deadline){
                    val left=deadline-SystemClock.elapsedRealtime()
                    val secs=(left+999)/1000
                    status.text=String.format(Locale.US,"Waiting for approval • %02d:%02d",secs/60,secs%60)
                    if(SystemClock.elapsedRealtime()>=nextPoll){
                        nextPoll=SystemClock.elapsedRealtime()+5000L
                        val poll=TvPairingHttp.post("/v1/pair/status",device)
                        if(poll.status!=200){status.text="Check approval: "+TvPairingHttp.message(poll.status);return@launch}
                        if(poll.data.optString("status")=="approved"){
                            val exchange=TvPairingHttp.post("/v1/pair/exchange",device)
                            if(exchange.status!=200){status.text="Finish sign-in: "+TvPairingHttp.message(exchange.status);return@launch}
                            val token=exchange.data.optString("token")
                            if(!TvPairingHttp.validId(token))error("Invalid credential")
                            if(!TvLinkedSession.save(this@TvPairingPreviewActivity,token)){
                                TvPairingHttp.post("/v1/tv/logout",token=token)
                                status.text="Secure session storage unavailable.";return@launch
                            }
                            val check=TvPairingHttp.post("/v1/tv/me",token=token)
                            if(check.status==200&&check.data.optBoolean("linked"))linked()
                            else {if(check.status==401)TvLinkedSession.clear(this@TvPairingPreviewActivity);status.text="Verify TV session: "+TvPairingHttp.message(check.status)}
                            return@launch
                        }
                    }
                    delay(1000L)
                }
                status.text="Code expired. Generate a new code."
            }catch(e:CancellationException){throw e}catch(_:Exception){status.text="Connection unavailable. Retry."}
            finally {
                clearCode()
                if(!isFinishing&&!isDestroyed&&!navigating&&logout.visibility!=View.VISIBLE){
                    if(checkingScreen.visibility==View.VISIBLE){
                        checkingStatus.text=status.text;checkingRetry.visibility=View.VISIBLE;checkingRetry.requestFocus()
                    } else {refresh.visibility=View.VISIBLE;refresh.requestFocus()}
                }
            }
        }
    }
    private fun linked(){
        TvLinkedSession.markVerified()
        verifiedSession=true
        clearCode();status.text="TV linked successfully."
        refresh.visibility=View.GONE;logout.visibility=View.VISIBLE;enter.visibility=View.VISIBLE
        enter.nextFocusLeftId=enter.id;enter.nextFocusRightId=logout.id
        logout.nextFocusLeftId=enter.id;logout.nextFocusRightId=logout.id
        if(entry)openProfiles()
        else enter.requestFocus()
    }
    private fun openProfiles(){
        if(!verifiedSession||navigating||isFinishing||isDestroyed)return
        navigating=true
        // Always open the explicit destination, even when pairing was opened
        // from My Profile rather than the launcher.
        startActivity(Intent(this,TvHomeActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        finish()
    }
    private fun signOut(){
        if(job?.isActive==true)return
        job=scope.launch {
            try{
                val token=TvLinkedSession.read(this@TvPairingPreviewActivity)
                if(token!=null){
                    val r=TvPairingHttp.post("/v1/tv/logout",token=token)
                    if(r.status!=200&&r.status!=401){status.text="Sign-out unavailable. Retry.";return@launch}
                }
                verifiedSession=false
                TvLinkedSession.clear(this@TvPairingPreviewActivity)
                status.text="Signed out. Generate a new code."
                logout.visibility=View.GONE;enter.visibility=View.GONE;refresh.visibility=View.VISIBLE;refresh.requestFocus()
                if(!entry){
                    startActivity(Intent(this@TvPairingPreviewActivity,TvPairingPreviewActivity::class.java).putExtra("pairing_entry",true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
                    finish()
                }
            }catch(e:CancellationException){throw e}catch(_:Exception){status.text="Sign-out unavailable. Retry."}
        }
    }
}
