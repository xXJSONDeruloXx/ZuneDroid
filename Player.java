package io.github.jsonderulo.zunedroid;

import android.app.*;
import android.os.*;
import android.content.*;
import android.content.res.Configuration;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.security.MessageDigest;
import java.util.Locale;

public class Player extends Activity {
    static final String CLASSIC="0aaa0fe19d261cef741cba4fa51876a112378e056679ad227efcd35604d5bb8e";
    static final String HD="f674a79af0db514aa934e4a630ee385f0445f9fab33bfe632da328fe55fd1702";
    static final String NK="81951eaf10feb868e2f2818aea64d15f0b2b6484458454c2655efd0668c13a11";
    static final int ACCENT=0xffff7451;
    LinearLayout root;
    Session session;
    ImageView display;
    TextView status, starting;
    boolean hd, importing, paused;
    int generation;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        root=new LinearLayout(this);
        root.setBackgroundColor(0xff100e13);
        root.setOnApplyWindowInsetsListener((v,i)-> {
            int p=dp(12);
            v.setPadding(i.getSystemWindowInsetLeft()+p,i.getSystemWindowInsetTop()+p,
                    i.getSystemWindowInsetRight()+p,i.getSystemWindowInsetBottom()+p);
            return i;
        });
        setContentView(root);
        library("");
    }

    int dp(int n) { return Math.round(n*getResources().getDisplayMetrics().density); }
    boolean wide() { return getResources().getConfiguration().orientation==Configuration.ORIENTATION_LANDSCAPE; }
    LinearLayout stack(boolean row) {
        LinearLayout v=new LinearLayout(this);
        v.setOrientation(row?LinearLayout.HORIZONTAL:LinearLayout.VERTICAL);
        v.setGravity(Gravity.CENTER);
        return v;
    }
    TextView label(String text,int size,int color) {
        TextView t=new TextView(this);
        t.setText(text);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(5),dp(6),dp(5),dp(6));
        return t;
    }
    TextView button(String name, boolean accent) {
        TextView t=label(name,17,accent?0xff17080a:Color.WHITE);
        GradientDrawable bg=new GradientDrawable();
        bg.setCornerRadius(dp(14));
        bg.setColor(accent?ACCENT:0xff29252e);
        t.setBackground(bg);
        t.setFocusable(true);
        t.setClickable(true);
        t.setOnFocusChangeListener((v,f)->bg.setStroke(dp(2),f?Color.WHITE:Color.TRANSPARENT));
        return t;
    }
    void library(String message) {
        generation++;
        if(session!=null) session.close();
        session=null;
        display=null;
        root.setKeepScreenOn(false);
        root.removeAllViews();
        root.setOrientation(LinearLayout.VERTICAL);
        ScrollView scroll=new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout list=stack(false);
        scroll.addView(list);
        root.addView(scroll,-1,-1);
        list.addView(label("ZuneDroid",38,Color.WHITE));
        list.addView(label("ZUNE 30    /    ZUNE HD",13,ACCENT));
        for(boolean model:new boolean[]{false,true}) {
            boolean ready=new File(folder(model),"ready").isFile();
            String name=model?"Zune HD":"Zune 30";
            TextView t=button((ready?"Start ":"Import ")+name+(model?"   ·   4.5":"   ·   3.3"),ready);
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(Math.min(dp(380),getResources().getDisplayMetrics().widthPixels-dp(52)),dp(62));
            lp.setMargins(0,dp(12),0,0);
            list.addView(t,lp);
            t.setOnClickListener(v->{
                if(ready) boot(model);
                else startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE),1);
            });
        }
        boolean ready=new File(folder(false),"ready").exists() && new File(folder(true),"ready").exists();
        String hint=ready?"Use the pad on Zune 30. On HD, press Home\nand swipe up to unlock.":"Choose KeelBaseline.cab for Zune 30\nor PavoBaseline.cab for Zune HD.\nFirmware stays on this device.";
        status=label(message.isEmpty()?hint:message,15,0xffc7bfcb);
        status.setPadding(dp(14),dp(22),dp(14),dp(12));
        list.addView(status);
    }
    File folder(boolean model) { return new File(getFilesDir(),model?"hd":"classic"); }
    String lib() { return getApplicationInfo().nativeLibraryDir; }

    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        if(result!=RESULT_OK || data==null || data.getData()==null || importing) return;
        Uri uri=data.getData();
        importing=true;
        root.removeAllViews();
        root.addView(label("Checking firmware…",20,ACCENT),-1,-1);
        new Thread(()->{
            File temp=new File(getFilesDir(),"incoming");
            try {
                MessageDigest hash=MessageDigest.getInstance("SHA-256");
                try(InputStream in=getContentResolver().openInputStream(uri); OutputStream out=new FileOutputStream(temp)){
                    byte[] buf=new byte[65536];
                    int n,total=0;
                    while((n=in.read(buf))!=-1) {
                        if((total+=n)>35832824) throw new IOException("File too large for either model.");
                        hash.update(buf,0,n);
                        out.write(buf,0,n);
                    }
                }
                StringBuilder sum=new StringBuilder();
                for(byte b:hash.digest()) sum.append(String.format(Locale.ROOT,"%02x",b&255));
                boolean model=HD.contentEquals(sum), raw=NK.contentEquals(sum);
                if(!model && !raw && !CLASSIC.contentEquals(sum)) throw new IOException("Unrecognized firmware. Choose KeelBaseline.cab 3.3 or PavoBaseline.cab 4.5.");
                File dir=folder(model);
                dir.mkdirs();
                if(!new File(dir,"ready").exists()) {
                    File cab=new File(dir,raw?"nk.bin":"update.cab");
                    if(!temp.renameTo(cab)) throw new IOException("Could not stage firmware.");
                    try {
                        try(DataInputStream stream=new DataInputStream(new BufferedInputStream(getAssets().open(dir.getName())));
                            RandomAccessFile disk=new RandomAccessFile(new File(dir,"disk"),"rw")){
                            disk.setLength(0);
                            disk.setLength(Long.reverseBytes(stream.readLong()));
                            while(stream.available()>0){
                                disk.seek(Long.reverseBytes(stream.readLong()));
                                byte[] block=new byte[Integer.reverseBytes(stream.readInt())];
                                stream.readFully(block);
                                disk.write(block);
                            }
                        }
                        if(!raw && new ProcessBuilder(lib()+"/libimport.so",dir.getName()).directory(dir)
                                .redirectError(new File(dir,"import.log")).start().waitFor()!=0)
                            throw new IOException("Firmware extraction failed.");
                        if(!new File(dir,"ready").createNewFile()) throw new IOException("Could not save setup.");
                    } finally { if(!raw) cab.delete(); }
                }
                runOnUiThread(()->{ importing=false; if(!isDestroyed()) boot(model); });
            } catch(Exception e) {
                runOnUiThread(()->{ importing=false; library(e.getMessage()); });
            } finally { temp.delete(); }
        }).start();
    }

    void boot(boolean model) {
        hd=model;
        int id=++generation;
        layoutPlayer();
        try {
            session=new Session(folder(hd),lib(),hd,
                bitmap->{
                    boolean lit=false;
                    for(int y=0;y<bitmap.getHeight() && !lit;y+=12)
                        for(int x=0;x<bitmap.getWidth();x+=12)
                            if((bitmap.getPixel(x,y)&0xffffff)>0) { lit=true; break; }
                    boolean visible=lit;
                    runOnUiThread(()->{
                        if(id==generation) {
                            if(visible) starting.setVisibility(View.GONE);
                            display.setImageBitmap(bitmap);
                        }
                    });
                },
                reason->runOnUiThread(()->{ if(id==generation) library(reason); }));
        } catch(IOException e) { library(e.toString()); }
    }
    void layoutPlayer() {
        root.removeAllViews();
        root.setKeepScreenOn(true);
        root.setOrientation(wide()?LinearLayout.HORIZONTAL:LinearLayout.VERTICAL);
        ImageView old=display;
        display=new ImageView(this);
        display.setBackgroundColor(Color.BLACK);
        display.setScaleType(ImageView.ScaleType.FIT_CENTER);
        if(old!=null) display.setImageDrawable(old.getDrawable());
        FrameLayout screen=new FrameLayout(this);
        screen.addView(display,-1,-1);
        starting=label(hd?"Starting Zune HD…\nFirst boot can take a minute.":"Starting Zune 30…",17,0xffd8d4da);
        screen.addView(starting,-1,-1);
        if(old!=null) starting.setVisibility(View.GONE);
        root.addView(screen,new LinearLayout.LayoutParams(wide()?0:-1,wide()?-1:0,1));
        if(hd) display.setOnTouchListener((v,e)->{
            if(session==null || display.getDrawable()==null) return true;
            Matrix inv=new Matrix();
            display.getImageMatrix().invert(inv);
            float[] xy={e.getX(),e.getY()};
            inv.mapPoints(xy);
            int a=e.getActionMasked();
            if(a<=3) session.touch((int)(xy[0]*32767/display.getDrawable().getIntrinsicWidth()),
                    (int)(xy[1]*32767/display.getDrawable().getIntrinsicHeight()),a==3?1:a);
            return true;
        });
        LinearLayout pad=stack(false);
        root.addView(pad,wide()?Math.min(dp(256),getResources().getDisplayMetrics().widthPixels*2/5):-1,wide()?-1:-2);
        if(hd) {
            row(pad,"Home","f1","Media","f2");
            row(pad,"Rotate","f3","Power","f4");
        } else {
            row(pad,"Back","backspace","▲","up","▶Ⅱ","spc");
            row(pad,"◀","left","OK","ret","▶","right");
            row(pad,"▼","down");
        }
        TextView exit=label("‹   Players",16,ACCENT);
        exit.setOnClickListener(v->library(""));
        pad.addView(exit,-1,dp(44));
    }
    void row(LinearLayout pad,String... pairs) {
        LinearLayout line=stack(true);
        pad.addView(line,-1,dp(56));
        for(int i=0;i<pairs.length;i+=2) {
            String code=pairs[i+1];
            TextView b=button(pairs[i],code.equals("ret") || code.equals("f1"));
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-1,1);
            lp.setMargins(dp(3),dp(3),dp(3),dp(3));
            line.addView(b,lp);
            b.setOnTouchListener((v,e)->{
                if(session==null) return true;
                int a=e.getActionMasked();
                if(a==0 || a==1 || a==3) {
                    v.setAlpha(a==0?0.55f:1);
                    session.key(code,a==0);
                }
                return true;
            });
        }
    }
    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        if(session!=null) {
            String code=null;
            switch(e.getKeyCode()) {
                case KeyEvent.KEYCODE_DPAD_UP: code="up"; break;
                case KeyEvent.KEYCODE_DPAD_DOWN: code="down"; break;
                case KeyEvent.KEYCODE_DPAD_LEFT: code="left"; break;
                case KeyEvent.KEYCODE_DPAD_RIGHT: code="right"; break;
                case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER:
                case KeyEvent.KEYCODE_BUTTON_A: code=hd?"f1":"ret"; break;
                case KeyEvent.KEYCODE_BUTTON_B: code=hd?"f2":"backspace"; break;
                case KeyEvent.KEYCODE_BUTTON_X: code=hd?"f3":"spc"; break;
            }
            if(code!=null) {
                if(e.getRepeatCount()==0) session.key(code,e.getAction()==0);
                return true;
            }
        }
        return super.dispatchKeyEvent(e);
    }
    @Override public void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c);
        if(session!=null) layoutPlayer();
        else if(!importing) library(status.getText().toString());
    }
    @Override public void onBackPressed() {
        if(session!=null) library("");
        else if(!importing) super.onBackPressed();
    }
    @Override protected void onStop() {
        paused=true;
        if(session!=null) session.send("stop");
        super.onStop();
    }
    @Override protected void onStart() {
        super.onStart();
        if(paused && session!=null) session.send("cont");
        paused=false;
    }
    @Override protected void onDestroy() {
        generation++;
        if(session!=null) session.close();
        super.onDestroy();
    }
}
