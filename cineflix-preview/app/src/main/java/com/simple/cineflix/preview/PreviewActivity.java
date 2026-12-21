package com.simple.cineflix.preview;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import androidx.media3.common.MediaItem;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.ui.PlayerView;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class PreviewActivity extends Activity {
    private static final int BLACK=0xff000000, WHITE=0xfffafafa, GRAY=0xffaaaaaa, PANEL=0xff181818, RED=0xffe50914;
    private static final int PICK_VIDEO=20;
    private static final String[] FILTERS={"Home","Movie","Series","Anime"};
    private static final class Title {
        final String name,kind,year,genre,desc; final int c1,c2;
        Title(String name,String kind,String year,String genre,String desc,int c1,int c2){
            this.name=name;this.kind=kind;this.year=year;this.genre=genre;this.desc=desc;this.c1=c1;this.c2=c2;
        }
    }
    // Original fictional UI fixtures only. These are not MovieBox catalog records.
    private final Title[] titles={
        new Title("After Midnight","Movie","2026","Thriller","A late-night journey through a city of secrets.",0xff2c425f,0xff120d21),
        new Title("The Last Horizon","Series","2026","Adventure","An expedition discovers a world beyond the map.",0xff34545b,0xff101e26),
        new Title("Silent City","Movie","2025","Drama","A stranger returns to the city that never forgot.",0xff896046,0xff292020),
        new Title("Neon Skies","Anime","2026","Sci-fi","Two friends cross a luminous futuristic skyline.",0xff504282,0xff251431),
        new Title("Northbound","Series","2025","Mystery","A remote station holds the clues to a vanished train.",0xff496e8e,0xff142032),
        new Title("The Wild Coast","Movie","2024","Adventure","A voyage along a rugged coastline changes everything.",0xff32665b,0xff192a26),
        new Title("Paper Stars","Anime","2025","Fantasy","An artist discovers constellations that come to life.",0xff93657a,0xff382040),
        new Title("Echo Valley","Series","2026","Drama","A family searches for answers in an isolated valley.",0xff806649,0xff28211a)
    };
    private final Handler handler=new Handler(Looper.getMainLooper());
    private LinearLayout root,body;
    private String tab="Home",filter="Home",screen="splash",query="";
    private int heroIndex=0;
    private Title selected;
    private ExoPlayer player;
    private SharedPreferences prefs;
    private TextView heroName,heroMeta,heroDots;
    private Poster heroArt;
    private final Runnable rotateHero=new Runnable(){
        public void run(){
            if ("main".equals(screen)&&"Home".equals(tab)&&"Home".equals(filter)&&heroArt!=null){
                heroIndex=(heroIndex+1)%titles.length; updateHero();
            }
            handler.postDelayed(this,5000);
        }
    };

    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        prefs=getSharedPreferences("cineflix_preview",MODE_PRIVATE);
        getWindow().setStatusBarColor(BLACK);getWindow().setNavigationBarColor(BLACK);
        splash();
        handler.postDelayed(()->{if(!isFinishing())showMain("Home");},1800);
        handler.postDelayed(rotateHero,5000);
    }
    private int dp(float v){return Math.round(v*getResources().getDisplayMetrics().density);}
    private LinearLayout col(){LinearLayout x=new LinearLayout(this);x.setOrientation(LinearLayout.VERTICAL);return x;}
    private LinearLayout row(){LinearLayout x=new LinearLayout(this);x.setOrientation(LinearLayout.HORIZONTAL);x.setGravity(Gravity.CENTER_VERTICAL);return x;}
    private GradientDrawable bg(int c,int radius){GradientDrawable g=new GradientDrawable();g.setColor(c);g.setCornerRadius(dp(radius));return g;}
    private TextView text(String s,float size,int c,boolean bold){
        TextView t=new TextView(this);t.setText(s);t.setTextColor(c);t.setTextSize(size);
        t.setFontFeatureSettings("kern");if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return t;
    }
    private TextView button(String s,boolean primary,Runnable click){
        TextView t=text(s,14,primary?BLACK:WHITE,true);t.setGravity(Gravity.CENTER);
        t.setBackground(bg(primary?WHITE:PANEL,8));t.setPadding(dp(12),dp(11),dp(12),dp(11));t.setOnClickListener(v->click.run());return t;
    }
    private void pad(LinearLayout l,int x,int y){l.setPadding(dp(x),dp(y),dp(x),dp(y));}
    private void line(LinearLayout l){View v=new View(this);v.setBackgroundColor(0xff292929);l.addView(v,new LinearLayout.LayoutParams(-1,dp(1)));}
    private void space(LinearLayout l,int n){l.addView(new View(this),new LinearLayout.LayoutParams(1,dp(n)));}
    private TextView logo(){TextView t=text("CINEFLIX",25,RED,true);t.setLetterSpacing(.09f);return t;}
    private void label(LinearLayout l,String s){TextView t=text(s,20,WHITE,true);t.setPadding(dp(16),dp(14),dp(16),dp(8));l.addView(t);}
    private void notice(LinearLayout l,String s){TextView t=text(s,12,GRAY,false);t.setPadding(dp(16),dp(6),dp(16),dp(8));l.addView(t);}
    private void startRoot(){
        releasePlayer();heroArt=null;root=col();root.setBackgroundColor(BLACK);setContentView(root);
    }
    private void splash(){
        screen="splash";startRoot();root.setGravity(Gravity.CENTER);
        TextView brand=logo();brand.setTextSize(42);root.addView(brand);
        space(root,12);root.addView(text("YOUR CINEMA. YOUR WORLD.",11,GRAY,true));
        space(root,20);root.addView(text("UI PREVIEW",10,GRAY,false));
    }
    private void showMain(String next){
        screen="main";tab=next;startRoot();
        LinearLayout bar=row();pad(bar,16,12);bar.addView(logo(),new LinearLayout.LayoutParams(0,-2,1));
        TextView search=text("⌕",32,WHITE,true);search.setGravity(Gravity.CENTER);search.setContentDescription("Search");
        bar.addView(search,new LinearLayout.LayoutParams(dp(42),dp(44)));search.setOnClickListener(v->showMain("Search"));
        TextView avatar=text("C",16,BLACK,true);avatar.setGravity(Gravity.CENTER);avatar.setBackground(bg(WHITE,12));bar.addView(avatar,new LinearLayout.LayoutParams(dp(34),dp(34)));avatar.setOnClickListener(v->showMain("Profile"));
        root.addView(bar);
        body=col();root.addView(body,new LinearLayout.LayoutParams(-1,0,1));
        switch(tab){case "Search":searchPage();break;case "Downloads":downloads();break;case "Profile":profile();break;default:home();}
        line(root);LinearLayout nav=row();nav.setBackgroundColor(0xff080808);
        String[] tabs={"Home","Search","Downloads","Profile"};String[] symbols={"⌂","⌕","↓","●"};
        for(int i=0;i<tabs.length;i++){
            String target=tabs[i];LinearLayout item=col();item.setGravity(Gravity.CENTER);pad(item,0,10);
            int c=target.equals(tab)?WHITE:GRAY;item.addView(text(symbols[i],23,c,true));
            item.addView(text(target,10,c,target.equals(tab)));nav.addView(item,new LinearLayout.LayoutParams(0,dp(66),1));
            item.setOnClickListener(v->showMain(target));
        }root.addView(nav);
    }
    private ScrollView scroll(LinearLayout target){ScrollView sv=new ScrollView(this);sv.setFillViewport(false);sv.setVerticalScrollBarEnabled(false);target.addView(sv,new LinearLayout.LayoutParams(-1,0,1));return sv;}
    private void home(){
        LinearLayout chips=row();pad(chips,16,6);for(String f:FILTERS){
            TextView t=button(f,f.equals(filter),()->{filter=f;showMain("Home");});
            LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);p.setMargins(0,0,dp(6),0);chips.addView(t,p);
        }body.addView(chips);
        ScrollView sv=scroll(body);LinearLayout content=col();sv.addView(content);
        if("Home".equals(filter)){
            FrameLayout hero=new FrameLayout(this);LinearLayout.LayoutParams hp=new LinearLayout.LayoutParams(-1,dp(320));hp.setMargins(dp(16),dp(8),dp(16),0);content.addView(hero,hp);
            heroArt=new Poster(titles[heroIndex]);hero.addView(heroArt,new FrameLayout.LayoutParams(-1,-1));heroArt.setContentDescription("Featured poster");
            LinearLayout copy=col();pad(copy,18,18);copy.setGravity(Gravity.CENTER_HORIZONTAL);
            GradientDrawable shade=new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,new int[]{0x00000000,0xdd000000,BLACK});copy.setBackground(shade);
            FrameLayout.LayoutParams cp=new FrameLayout.LayoutParams(-1,dp(166),Gravity.BOTTOM);hero.addView(copy,cp);
            heroName=text("",25,WHITE,true);heroName.setGravity(Gravity.CENTER);copy.addView(heroName);
            heroMeta=text("",12,GRAY,false);heroMeta.setGravity(Gravity.CENTER);copy.addView(heroMeta);space(copy,12);
            LinearLayout actions=row();actions.setGravity(Gravity.CENTER);
            actions.addView(button("▶  Play",true,()->details(titles[heroIndex])),new LinearLayout.LayoutParams(0,-2,1));
            View gap=new View(this);actions.addView(gap,new LinearLayout.LayoutParams(dp(8),1));
            actions.addView(button("ⓘ  Details",false,()->details(titles[heroIndex])),new LinearLayout.LayoutParams(0,-2,1));copy.addView(actions);
            heroDots=text("",11,GRAY,true);heroDots.setGravity(Gravity.CENTER);content.addView(heroDots,new LinearLayout.LayoutParams(-1,dp(24)));
            heroArt.setOnTouchListener(new View.OnTouchListener(){float start;public boolean onTouch(View v,MotionEvent e){if(e.getAction()==MotionEvent.ACTION_DOWN){start=e.getX();return true;}if(e.getAction()==MotionEvent.ACTION_UP){float delta=e.getX()-start;if(Math.abs(delta)>dp(30)){heroIndex=(heroIndex+(delta<0?1:titles.length-1))%titles.length;updateHero();}else details(titles[heroIndex]);return true;}return true;}});
            updateHero();shelf(content,"Trending Now","Home");shelf(content,"Movies","Movie");shelf(content,"Popular Series","Series");shelf(content,"Anime","Anime");
        }else{label(content,filter.equals("Movie")?"Movies":filter);grid(content,filter,"");}
        notice(content,"MovieBox • UI preview • fictional sample catalog");
    }
    private void updateHero(){
        if(heroArt==null)return;Title t=titles[heroIndex];heroArt.title=t;heroArt.invalidate();
        heroName.setText(t.name);heroMeta.setText(t.year+"  •  "+t.genre+"  •  "+t.kind);
        StringBuilder dots=new StringBuilder();for(int i=0;i<titles.length;i++)dots.append(i==heroIndex?"●  ":"○  ");heroDots.setText(dots);
    }
    private void shelf(LinearLayout l,String name,String kind){
        label(l,name);HorizontalScrollView h=new HorizontalScrollView(this);h.setHorizontalScrollBarEnabled(false);
        LinearLayout items=row();pad(items,16,2);h.addView(items);
        for(Title t:titles)if("Home".equals(kind)||t.kind.equals(kind)){
            LinearLayout tile=tile(t);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(dp(116),-2);p.setMargins(0,0,dp(10),0);items.addView(tile,p);
        }l.addView(h);
    }
    private LinearLayout tile(Title t){
        LinearLayout l=col();Poster art=new Poster(t);l.addView(art,new LinearLayout.LayoutParams(-1,dp(160)));
        TextView title=text(t.name,13,WHITE,true);title.setMaxLines(1);title.setEllipsize(android.text.TextUtils.TruncateAt.END);title.setPadding(0,dp(7),0,0);l.addView(title);
        TextView meta=text(t.year+"  •  "+t.kind,11,GRAY,false);l.addView(meta);l.setOnClickListener(v->details(t));return l;
    }
    private void grid(LinearLayout l,String kind,String q){
        l.removeAllViews();ArrayList<Title> list=new ArrayList<>();
        for(Title t:titles)if(("Home".equals(kind)||t.kind.equals(kind))&&(q.isEmpty()||(t.name+" "+t.genre).toLowerCase(Locale.ROOT).contains(q.toLowerCase(Locale.ROOT))))list.add(t);
        if(list.isEmpty()){notice(l,"No matching sample titles.");return;}
        for(int i=0;i<list.size();i+=3){
            LinearLayout row=row();row.setGravity(Gravity.TOP);pad(row,12,5);
            for(int j=0;j<3;j++){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);p.setMargins(dp(4),0,dp(4),0);
                if(i+j<list.size())row.addView(tile(list.get(i+j)),p);else row.addView(new View(this),p);
            }l.addView(row);
        }
    }
    private void searchPage(){
        EditText search=new EditText(this);search.setSingleLine(true);search.setTextColor(WHITE);search.setHintTextColor(GRAY);search.setTextSize(15);search.setHint("Search movies, series, anime");search.setPadding(dp(16),dp(10),dp(16),dp(10));search.setBackground(bg(PANEL,12));
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,dp(50));p.setMargins(dp(16),dp(6),dp(16),dp(8));body.addView(search,p);
        TextView hint=text("Explore titles",18,WHITE,true);hint.setPadding(dp(16),dp(8),dp(16),dp(6));body.addView(hint);
        ScrollView sv=scroll(body);LinearLayout results=col();sv.addView(results);search.setText(query);grid(results,"Home",query);
        search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int c,int a){}public void onTextChanged(CharSequence s,int st,int before,int count){query=s.toString();hint.setText(query.isBlank()?"Explore titles":"Search results");grid(results,"Home",query);}public void afterTextChanged(Editable e){}});
        body.setFocusableInTouchMode(true);body.requestFocus();
    }
    private void details(Title t){
        selected=t;screen="details";startRoot();LinearLayout top=row();pad(top,16,8);
        top.addView(button("‹ Back",false,()->showMain(tab)));root.addView(top);
        ScrollView sv=scroll(root);LinearLayout l=col();sv.addView(l);
        Poster art=new Poster(t);LinearLayout.LayoutParams ap=new LinearLayout.LayoutParams(-1,dp(225));ap.setMargins(dp(16),0,dp(16),0);l.addView(art,ap);
        LinearLayout info=col();pad(info,16,12);l.addView(info);
        info.addView(text(t.name,28,WHITE,true));space(info,6);info.addView(text(t.year+"   •   "+t.kind+"   •   "+t.genre,13,GRAY,false));space(info,14);
        info.addView(button("▶  Play local video",true,this::pickVideo),new LinearLayout.LayoutParams(-1,-2));space(info,8);
        info.addView(button("↓  Open offline library",false,()->showMain("Downloads")),new LinearLayout.LayoutParams(-1,-2));space(info,12);
        info.addView(text(t.desc,14,WHITE,false));space(info,8);info.addView(text("Fictional preview title. No stream is attached.",12,GRAY,false));
        if(!"Movie".equals(t.kind)){space(info,20);info.addView(text("Season 1",18,WHITE,true));space(info,8);
            for(int i=1;i<=6;i++){final int ep=i;LinearLayout e=row();pad(e,4,8);Poster thumb=new Poster(t);e.addView(thumb,new LinearLayout.LayoutParams(dp(100),dp(62)));LinearLayout d=col();pad(d,12,0);d.addView(text("S1E"+ep+"  Episode "+ep,14,WHITE,true));d.addView(text("Preview episode",12,GRAY,false));e.addView(d,new LinearLayout.LayoutParams(0,-2,1));info.addView(e);line(info);e.setOnClickListener(v->pickVideo());}
        }shelf(l,"More Like This","Home");
    }
    private void downloads(){
        label(body,"Downloads");notice(body,"Offline library • open a video already saved on this device.");
        LinearLayout l=col();pad(l,16,12);body.addView(l);
        l.addView(button("＋  Add local video",true,this::pickVideo),new LinearLayout.LayoutParams(-1,-2));space(l,14);
        String last=prefs.getString("last_video",null);
        if(last!=null){l.addView(button("▶  Recently opened video",false,()->play(Uri.parse(last))),new LinearLayout.LayoutParams(-1,-2));space(l,8);l.addView(button("Remove from library",false,()->{prefs.edit().remove("last_video").apply();showMain("Downloads");}));}
        else l.addView(text("No offline videos added yet.",14,GRAY,false));
    }
    private void profile(){
        label(body,"My Profile");LinearLayout l=col();pad(l,16,8);body.addView(l);
        TextView name=text("CineFlix Guest",21,WHITE,true);l.addView(name);space(l,8);l.addView(text("Local preview profile",13,GRAY,false));space(l,24);
        l.addView(button("Settings  ›",false,this::settings));space(l,10);l.addView(button("About CineFlix Preview  ›",false,()->new AlertDialog.Builder(this).setTitle("CineFlix Preview").setMessage("Independent UI preview using original fictional titles. MovieBox live catalog is not connected. No accounts or network requests.").setPositiveButton("Close",null).show()));
    }
    private void settings(){
        screen="settings";startRoot();LinearLayout top=row();pad(top,16,8);top.addView(button("‹ Back",false,()->showMain("Profile")));root.addView(top);label(root,"Settings");
        LinearLayout l=col();pad(l,16,8);root.addView(l);l.addView(text("Content source",13,GRAY,false));space(l,6);l.addView(text("MovieBox · not connected",17,WHITE,true));space(l,16);line(l);space(l,16);
        l.addView(text("Playback preference",13,GRAY,false));space(l,8);l.addView(button("Quality: "+prefs.getString("quality","Auto"),false,()->new AlertDialog.Builder(this).setTitle("Video quality").setItems(new String[]{"Auto","High","720p","480p"},(d,i)->{prefs.edit().putString("quality",new String[]{"Auto","High","720p","480p"}[i]).apply();settings();}).show()));
        space(l,16);l.addView(text("Separate preview app • no Firebase or live provider authentication.",12,GRAY,false));
    }
    private void pickVideo(){
        Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT);intent.addCategory(Intent.CATEGORY_OPENABLE);intent.setType("video/*");intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        try{startActivityForResult(intent,PICK_VIDEO);}catch(Exception e){Toast.makeText(this,"No file picker available",Toast.LENGTH_SHORT).show();}
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request==PICK_VIDEO&&result==RESULT_OK&&data!=null&&data.getData()!=null){
            Uri uri=data.getData();try{getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);prefs.edit().putString("last_video",uri.toString()).apply();}catch(Exception ignored){}
            play(uri);
        }
    }
    private void play(Uri uri){
        screen="player";startRoot();getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        LinearLayout top=row();pad(top,12,8);top.addView(button("‹ Back",false,this::exitPlayer));TextView name=text(selected==null?"Local video":selected.name,15,WHITE,true);name.setPadding(dp(12),0,0,0);top.addView(name,new LinearLayout.LayoutParams(0,-2,1));root.addView(top);
        try{
            player=new ExoPlayer.Builder(this).build();PlayerView view=new PlayerView(this);view.setPlayer(player);view.setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING);
            root.addView(view,new LinearLayout.LayoutParams(-1,0,1));player.setMediaItem(MediaItem.fromUri(uri));player.prepare();player.setPlayWhenReady(true);
            LinearLayout controls=row();pad(controls,12,8);
            controls.addView(button("Audio",false,()->new AlertDialog.Builder(this).setTitle("Audio").setMessage("The local video's available audio tracks are used by Media3.").setPositiveButton("OK",null).show()),new LinearLayout.LayoutParams(0,-2,1));
            controls.addView(button("Quality",false,()->new AlertDialog.Builder(this).setTitle("Quality").setMessage("Local files play at their stored resolution. No remote quality variants are available.").setPositiveButton("OK",null).show()),new LinearLayout.LayoutParams(0,-2,1));root.addView(controls);
        }catch(Exception e){releasePlayer();Toast.makeText(this,"Unable to open local video",Toast.LENGTH_LONG).show();showMain("Downloads");}
    }
    private void exitPlayer(){releasePlayer();getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);if(selected!=null&&"Home".equals(tab))details(selected);else showMain(tab);}
    private void releasePlayer(){if(player!=null){player.release();player=null;}}
    @Override protected void onPause(){super.onPause();if(player!=null)player.pause();}
    @Override public void onBackPressed(){if("player".equals(screen))exitPlayer();else if("details".equals(screen))showMain(tab);else if("settings".equals(screen))showMain("Profile");else if(!"Home".equals(tab))showMain("Home");else super.onBackPressed();}
    @Override public void onConfigurationChanged(Configuration config){super.onConfigurationChanged(config);}
    @Override protected void onDestroy(){handler.removeCallbacksAndMessages(null);releasePlayer();super.onDestroy();}
    private final class Poster extends View{
        Title title;final Paint paint=new Paint(3);
        Poster(Title t){super(PreviewActivity.this);title=t;setBackground(bg(PANEL,9));setClipToOutline(true);}
        @Override protected void onDraw(Canvas c){
            super.onDraw(c);float w=getWidth(),h=getHeight();if(w==0||h==0)return;
            paint.setShader(new LinearGradient(0,0,w,h,new int[]{title.c1,title.c2,BLACK},null,Shader.TileMode.CLAMP));c.drawRect(0,0,w,h,paint);paint.setShader(null);
            paint.setColor(0x228fffff);c.drawCircle(w*.72f,h*.24f,w*.29f,paint);paint.setColor(0x33000000);
            for(int i=0;i<5;i++)c.drawRect(w*i/5,h*(.48f+(i%3)*.09f),w*(i+1)/5-2,h,paint);
            paint.setColor(0x10000000);paint.setStrokeWidth(dp(1));for(int i=0;i<7;i++)c.drawLine(0,h*.12f*i,w,h*.12f*i,paint);
            paint.setColor(WHITE);paint.setTypeface(Typeface.create("sans-serif-condensed",Typeface.BOLD));paint.setTextAlign(Paint.Align.CENTER);paint.setTextSize(Math.min(w*.12f,dp(24)));
            String[] words=title.name.toUpperCase(Locale.ROOT).split(" ");String a="",b="";
            for(String word:words){if(a.length()+word.length()<=12&&b.isEmpty())a+=(a.isEmpty()?"":" ")+word;else b+=(b.isEmpty()?"":" ")+word;}
            if(a.isEmpty()){a=b;b="";}c.drawText(a,w/2,h*.66f,paint);if(!b.isEmpty())c.drawText(b,w/2,h*.66f+paint.getTextSize()*1.12f,paint);
        }
    }
}
