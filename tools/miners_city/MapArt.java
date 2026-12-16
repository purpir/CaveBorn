/*
 * Original ink artwork for the city chart. Run from the repository root with
 * java -Djava.awt.headless=true tools/miners_city/MapArt.java
 * No dependencies or fonts. The game places type and district vignettes separately.
 */
import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.*;
import java.util.Random;
import javax.imageio.ImageIO;
import static java.lang.Math.*;

public class MapArt {
    static final Path OUT = Path.of("src/main/resources/assets/caveborn/textures/gui");
    static final int SCALE=3, INK=0x402419, RUST=0xa04724, GOLD=0xd5913f, BONE=0xffe6a8,
        SAND=0xdbaf6d, SHADOW=0x704128, TEAL=0x386961, BLUE=0x619e96, RED=0x9d271c;
    static final Random rng = new Random(455911);
    static BufferedImage image;
    static Graphics2D g;
    static double rand(double lo,double hi){ return lo+rng.nextDouble()*(hi-lo); }
    static void canvas(int w,int h){
        image=new BufferedImage(w*SCALE,h*SCALE,BufferedImage.TYPE_INT_ARGB);
        g=image.createGraphics();
        g.scale(SCALE,SCALE);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL,RenderingHints.VALUE_STROKE_PURE);
        g.setStroke(new BasicStroke(.45f));
    }
    static void tone(int rgb,int alpha){g.setColor(new Color((alpha<<24)|rgb,true));}
    static void stroke(double w){ g.setStroke(new BasicStroke((float)w,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND)); }
    static void wash(int color,int alpha,double x,double y,double rx,double ry){
        tone(color,alpha);
        g.fill(new Ellipse2D.Double(x-rx,y-ry,rx*2,ry*2));
    }
    static void spot(int color,int alpha,double x,double y,double r){
        wash(color,alpha,x,y,r,r);
    }

    // Slightly irregular pen strokes, with more drift on long spans.
    static Path2D line(double... p){
        Path2D path=new Path2D.Double();
        path.moveTo(p[0],p[1]);
        for(int i=2;i<p.length;i+=2){
            double x=p[i-2],y=p[i-1],dx=p[i]-x,dy=p[i+1]-y;
            int n=(int)(hypot(dx,dy)/3)+1;
            double bow=rand(-1,1)*min(1.05,n*.08);
            for(int j=1;j<n;j++){
                double t=(double)j/n, drift=sin(PI*t)*bow;
                path.lineTo(x+dx*t+drift+rand(-.18,.18),y+dy*t+drift+rand(-.18,.18));
            }
            path.lineTo(p[i],p[i+1]);
        }
        return path;
    }
    static void pen(int color,int a,double w,double... p){
        tone(color,a);stroke(w);g.draw(line(p));
    }
    static void ink(double w,double... p){ pen(INK,230,w,p); }
    static void patch(int color,int a,double... p){ tone(color,a);g.fill(line(p)); }
    static void shape(int color,double... p){
        Path2D outline=line(p);
        outline.closePath();
        tone(color,255);g.fill(outline);
        stroke(.88);tone(INK,245);g.draw(outline);
        pen(SHADOW,110,.37,p);
    }
    static void oval(int c,double x,double y,double rx,double ry,double w){
        var b=new Ellipse2D.Double(x-rx,y-ry,rx*2,ry*2);
        tone(c,255);g.fill(b);stroke(w);tone(INK,240);g.draw(b);
    }
    static void box(int color,double x,double y,double w,double h){
        shape(color,x,y,x+w,y,x+w,y+h,x,y+h);
    }
    static void hatch(double x,double y,double w,double h,double step){
        for(double i=0;i<w;i+=step)
            pen(INK,130,rand(.25,.55),x+i,y+h,x+i+min(h*.6,w-i),y+max(0,h-(w-i)*1.6)+rand(-.3,.3));
    }
    static void arcs(int c,int a,double w,double x,double y,double rx,double ry,double begin,double end){
        double[] p=new double[82];
        for(int j=0;j<=40;j++) {
            double t=begin+(end-begin)*j/40;
            p[2*j]=x+cos(t)*(rx+rand(-.32,.32));
            p[2*j+1]=y+sin(t)*(ry+rand(-.34,.34));
        }
        pen(c,a,w,p);
    }
    static void bolt(int c,double x,double y,double size){
        var old=g.getTransform();
        g.translate(x,y);g.scale(size,size);
        shape(c,0,-8,5,-8,1,-1,5,-1,-4,8,-2,1,-5,1);
        pen(BONE,220,.75,1,-7,-2,-1);
        g.setTransform(old);
    }
    static void gem(int c,double x,double y,double h){
        double w=h*.3;
        shape(c,x-w,y-h*.5,x,y-h,x+w,y-h*.5,x,y);
        patch(INK,100,x,y-h,x+w,y-h*.5,x,y);
        pen(BONE,180,.55,x-w*.6,y-h*.53,x,y-h*.86);
    }
    static void rock(double x,double y,double w,double h){
        patch(SHADOW,36,x-w,y,x-.17*w,y-h,x+w,y);
        patch(SHADOW,53,x+.25*w,y,x-.17*w,y-h,x+w,y);
        pen(SHADOW,180,.46,x-w,y,x-.55*w,y-h*.34,x-.17*w,y-h,x+.13*w,y-h*.46,x+w,y);
        for(int i=1;i<=5;i++){
            double t=i/6.;
            pen(INK,115,.35,x-.17*w+w*t*.5,y-h+h*t,x+w*t*.92,y-h+h*t+.8);
        }
    }
    static void gravel(double x,double y,int count){
        for(int i=0;i<count;i++){
            double a=rand(-.8,1);
            pen(SHADOW,155,rand(.3,.56),x+a*5,y+rand(-1,1),x+a*5+rand(.4,2.4),y+rand(-1,1));
        }
    }

    static void parchment(){
        canvas(500,310);
        Path2D border=new Path2D.Double();
        border.moveTo(6,7);
        for(int edge=0;edge<4;edge++){
            int len=edge%2==0?488:298;
            for(int i=0;i<=len;i+=2){
                double k=rand(-1,1)+.9*sin(i*.08)+.65*cos(i*.23)+(rand(0,1)<.032?rand(1,4):0);
                if(edge==0) border.lineTo(6+i,6+k);
                if(edge==1) border.lineTo(494-k,6+i);
                if(edge==2) border.lineTo(494-i,304-k);
                if(edge==3) border.lineTo(6+k,304-i);
            }
        }
        border.closePath();
        for(int i=5;i>=0;i--){
            g.translate(1,2);
            stroke(i+1);tone(0x140b04,65);g.draw(border);
            g.translate(-1,-2);
        }
        tone(0xebcc8a,255);g.fill(border);
        g.setClip(border);
        for(int i=0;i<2000;i++){
            double r=rand(2,33);
            wash(rng.nextBoolean()?BONE:0x89461d,4,rand(0,500),rand(0,310),r,r*.61);
        }
        for(int i=0;i<95;i++){
            double x=rand(0,500),y=rand(0,310),r=rand(.3,5);
            for(int j=0;j<20;j++)spot(0x873519,6,x+rand(-r,r),y+rand(-r,r),r*rand(.12,.7));
        }
        for(int i=0;i<1250;i++){
            int side=rng.nextInt(4);
            double x=side<2?rand(0,500):side==2?6:494;
            double y=side>=2?rand(0,310):side==0?6:304;
            spot(SHADOW,11,x,y,rand(.5,14));
        }
        for(int w=36;w>0;w-=2){
            tone(0x793009,w>12?3:12);stroke(w);g.draw(border);
        }
        stroke(2);tone(INK,210);g.draw(border);
        for(int k:new int[]{132,232,348}) {
            for(int i=7;i>0;i--) {
                pen(0x944d1e,14,i,k,7,k,303);
                pen(BONE,16,i,k+2,7,k+2,303);
            }
        }
        pen(INK,40,1.3,6,155,494,155);
        pen(BONE,115,1.1,6,156,494,156);
        for(int i=0;i<5;i++){
            double x=i==0?459:i==1?55:rand(20,480),y=i==0?266:i==1?80:rand(20,290),r=rand(10,30);
            for(int j=0;j<5;j++)arcs(SHADOW,10,.5,x,y,r+j*.45,r+j*.45,rand(0,2),rand(4,6.2));
        }
        for(int d:new int[]{13,15})
            pen(INK,170,d==13?.8:.34,d,d,500-d,d,500-d,310-d,d,310-d,d,d);
        for(int x:new int[]{19,481}) for(int y:new int[]{19,291}){
            int a=x<100?1:-1,b=y<100?1:-1;
            pen(INK,210,1.1,x,y+14*b,x,y,x+14*a,y);
            shape(SAND,x,y-4,x+4,y,x,y+4,x-4,y);
            spot(INK,230,x,y,1);
        }
        // The margin is a separate column of notes on the same sheet.
        pen(SHADOW,170,.9,348,24,348,285);
        pen(SHADOW,160,.38,351,26,351,283);
        gem(RUST,349.5,30,10);gem(RUST,349.5,290,10);
        for(int y:new int[]{79,140,196}){
            pen(SHADOW,160,.55,366,y,462,y);
            shape(SHADOW,409,y,414,y-1.6,419,y,414,y+1.6);
        }
        for(int x=23;x<340;x+=8){
            double h=rand(3,10);
            rock(x,45,rand(3,7),h);
            rock(x,281,rand(3,7),rand(2,8));
        }
        for(int y=58;y<267;y+=(int)rand(7,15)){
            rock(22,y,5,rand(5,11));rock(341,y,5,rand(4,10));
        }
        for(int x:new int[]{132,232}) canal(x);
        for(int y:new int[]{82,156,230}){
            road(29,y,335,y);
            for(int x:new int[]{132,232}) bridge(x,y);
        }
        for(int x:new int[]{82,182,282}) road(x,48,x,270);
        for(int x:new int[]{48,153,252,304})for(int y:new int[]{121,195}){
            for(int k=0;k<3;k++) rock(x+k*5,y+rand(-2,3),rand(4,7),rand(4,10));
            if(rng.nextBoolean())gem(TEAL,x-4,y,rand(6,10));
            gravel(x,y+3,6);
        }
        // Footpath down into the shaft underneath the plaza.
        for(int k=0;k<27;k++){
            double x=200+k*6,y=190+.01*(x-200)+sin(k*.32)*2;
            pen(RED,209,.96,x,y,x+2.7,y+cos(k*.32));
        }
        pen(RED,210,1,359,191,365,196,371,208,372,222,381,231);
        pen(RED,220,1.35,374,230,381,231,381,224);
        tracks();
        compass(414,48);
        banner();
        wax(476,24);
    }
    static void road(int x,int y,int X,int Y){
        int dx=x==X?1:0,dy=y==Y?1:0;
        pen(SHADOW,122,5.1,x,y,X,Y);
        pen(BONE,245,4,x,y,X,Y);
        for(int i=0;i<abs(x-X)+abs(y-Y);i+=4){
            double a=x+dy*i,b=y+dx*i;
            pen(SHADOW,132,.6,a,b,a+dy*1.6,b+dx*1.6);
        }
    }
    static void canal(int x){
        for(int k=0;k<2;k++){
            int width= k==0?14:12;
            pen(k==0?SHADOW:0x699e91,k==0?170:255,width,x,50,x-1,103,x+1,167,x,206,x,269);
        }
        for(int i=0;i<130;i++){
            double u=x+rand(-5,3),v=rand(48,270);
            pen(i%2==0?BONE:TEAL,rand(0,1)>.55?170:108,rand(.3,.8),u,v,u+rand(.8,3),v+rand(-.68,.7));
        }
        for(int i:new int[]{-1,1}) for(int y=54;y<270;y+=8){
            pen(INK,146,.49,x+7*i,y,x+7*i+rand(-.7,.7),y+6);
            if(rng.nextBoolean())gravel(x+i*10,y,3);
        }
    }
    static void bridge(int x,int y){
        box(GOLD,x-10,y-4,20,8);
        for(int i=-9;i<=9;i+=2)ink(.6,x+i,y-4,x+i+.5,y+4);
        for(int s:new int[]{-1,1}){
            ink(1.1,x-10,y+4*s,x+10,y+4*s);
            for(int t:new int[]{-1,1}) oval(BONE,x+t*10,y+s*4,1.2,1.2,.7);
        }
    }
    static void tracks(){
        for(int i=0;i<4;i++){
            var old=g.getTransform();
            int len=i%2==0?306:222;
            g.translate(i==0||i==3?29:335,i<2?48:270);
            g.rotate(i*PI*.5);
            for(int x=11;x<len-10;x+=4)pen(INK,214,1.34,x,-3.1,x,3.2);
            for(int y:new int[]{-2,2}){
                ink(.93,10,y,len-10,y);
                arcs(INK,230,.93,len-10,10,10-y,10-y,-PI/2,0);
            }
            for(double a=-1.25;a<0;a+=.36)
                ink(1.14,len-10+cos(a)*7,10+sin(a)*7,len-10+cos(a)*13,10+sin(a)*13);
            g.setTransform(old);
        }
        for(int x:new int[]{68,174,276}){
            shape(SHADOW,x-7,261,x+7,261,x+5,267,x-5,267);
            for(int dx:new int[]{-4,4}){
                oval(SAND,x+dx,268,1.6,1.6,.7);rock(x+dx*.5,261,4,4);
            }
            pen(BONE,220,.5,x-6,262,x+6,262);
        }
    }
    static void compass(int x,int y){
        var old=g.getTransform();
        g.translate(x,y);
        for(double r:new double[]{16,21,23}) arcs(INK,195,.53,0,0,r,r,0,2*PI);
        for(int i=0;i<32;i++){
            ink(.45,0,-21,0,i%2==0?-18:-20);
            g.rotate(PI/16);
        }
        for(int i=0;i<8;i++){
            int len=i%2==0?26:14;
            int c=i==0?RED:i%2==0?TEAL:SHADOW;
            shape(BONE,0,-len,3,0,-3,0);
            patch(c,255,0,-len,0,0,-3,0);
            g.rotate(PI/4);
        }
        oval(GOLD,0,0,3.5,3.5,.87);spot(INK,255,0,0,1.4);
        g.setTransform(old);
    }
    static void banner(){
        for(int s:new int[]{-1,1}){
            var old=g.getTransform();
            g.translate(182,0);g.scale(s,1);
            shape(0xc38543,46,22,93,22,86,29,92,36,49,35);
            shape(SHADOW,59,25,74,34,59,39);
            hatch(74,29,9,5,2);
            for(int k:new int[]{1,-1}){
                pen(INK,255,3,117-9*k,36,117+9*k,20);
                pen(GOLD,255,1.4,117-9*k,36,117+9*k,20);
                shape(TEAL,117+2*k,18,117+6*k,18,117+13*k,23,117+15*k,28,117+10*k,24);
            }
            g.setTransform(old);
        }
        shape(BONE,108,18,183,16,256,18,256,37,182,39,108,37);
        pen(RUST,210,.62,110,20,182,18,254,20);
        pen(RUST,210,.62,110,35,182,37,254,35);
        for(int x:new int[]{116,248})gem(RUST,x,31,7);
    }
    static void wax(double x,double y){
        spot(INK,96,x+1,y+1,10.5);
        for(double a=0;a<6.28;a+=.41)
            spot(0x802719,255,x+cos(a)*8,y+sin(a)*8,rand(2.2,3.4));
        oval(0xa73520,x,y,9.3,9.3,.76);
        arcs(0xf39251,215,1,x,y,8,8,PI,PI*1.5);
        arcs(0x701916,255,1.2,x,y,7.3,7.3,0,6.3);
        for(int s:new int[]{1,-1})pen(BONE,255,1.6,x-3.1,y-3.1*s,x+3.1,y+3.1*s);
    }
    // Each district is a loose pen drawing on transparent paper, centred on (0,0).
    static void ground(){
        for(int i=0;i<15;i++)wash(SHADOW,10,rand(-4,4),rand(15,19),rand(21,35),rand(2,5));
        for(int i=0;i<16;i++){
            double x=rand(-36,31),y=rand(16,23);
            pen(INK,rand(0,1)<.25?120:200,.46,x,y,x+rand(2,7),y-.7);
        }
        for(int s:new int[]{-1,1}){
            gravel(s*31,15,12);
            for(int i=0;i<6;i++)pen(TEAL,204,.65,s*25+i,16,s*25+i+rand(-2,2),rand(10,15));
        }
    }
    static void flag(int x,int y,int c){
        ink(.97,x,y,x,y-10);
        shape(c,x,y-10,x+6,y-9,x+11,y-10,x+9,y-7,x+11,y-5,x+6,y-4,x,y-5);
        pen(BONE,165,.6,x+2,y-9,x+5,y-8);
    }
    static void cabin(double x,double y,double z,int color){
        var old=g.getTransform();
        g.translate(x,y);g.scale(z,z);
        shape(0xd29656,-13,0,-13,-13,-4,-23,5,-12,5,0);
        shape(0x906039,5,-12,14,-14,14,-2,5,0);
        for(int i=-3;i>=-12;i-=3){
            pen(INK,186,.58,-13,i,5,i);
            ink(.62,5,i,14,i-2);
        }
        hatch(6,-10,7,9,1.35);
        box(SHADOW,-7,-10,6,10);
        pen(GOLD,172,.68,-3,-9,-3,-1);
        box(BONE,-12,-9,3.8,4);
        box(BONE,.4,-9,3.8,4);
        ink(.6,-10,-9,-10,-5,2,-5,2,-9);
        shape(color,-5,-24,5,-25,17,-14,5,-11);
        for(int i=0;i<3;i++)pen(BONE,155,.53,-2+i*3,-23,8+i*3,-13);
        ink(.58,0,-18,11,-20);
        shape(BONE,-16,-12,-5,-25,7,-12,4,-12,-5,-22,-13,-12);
        ink(.8,-13,-12,-13,0,5,0,5,-12);
        oval(INK,-4.5,-15,2,2,.56);
        spot(BONE,220,-4.5,-15,1);
        g.setTransform(old);
    }
    static void chimney(double x,double y,double h){
        box(0xb35e39,x,y,6,h);
        box(SHADOW,x-1,y-2,8,2.4);
        hatch(x+3,y+1,3,h-1,1.3);
        for(int i=2;i<h;i+=3)ink(.42,x,y+i,x+6,y+i);
    }
    static void smoke(int x,int y){
        for(int i=0;i<6;i++){
            double t=i*1.6;
            wash(SHADOW,54,x+t,y-i,2+i*.55,2+i*.31);
        }
        pen(INK,170,.56,x-1,y,x-2,y-2,x,y-4,x+4,y-4,x+5,y-7,x+10,y-8);
        pen(SHADOW,143,.51,x+3,y,x+6,y-1,x+6,y-3,x+11,y-4,x+14,y-6);
    }
    static void crate(double x,double y,double size){
        var old=g.getTransform();g.translate(x,y);g.scale(size,size);
        shape(0xa0562a,0,0,0,-10,3,-12,3,-2);
        box(GOLD,-10,-10,10,10);
        shape(SAND,-10,-10,0,-10,3,-12,-7,-12);
        ink(.74,-9,-9,-1,-1);ink(.74,-1,-9,-9,-1);
        g.setTransform(old);
    }
    static void hall(){
        for(int s:new int[]{-1,1}){
            int x=s*19;
            box(SAND,x-5,-3,10,19);
            hatch(x-5,-3,4,19,1.4);
            shape(RED,x-7,-3,x,-14,x+7,-3);
            box(INK,x-1,1,2,7);
            ink(.6,x-5,10,x+5,10);
        }
        box(GOLD,-15,-2,30,18);
        for(int i=-12;i<=12;i+=6){
            box(BONE,i-1.6,0,3.2,15);
            ink(.6,i+1,0,i+1,15);
        }
        shape(RUST,-19,-2,0,-15,19,-2);
        shape(BONE,-14,-4,0,-12,14,-4);
        box(INK,-4,6,8,10);
        for(int i=0;i<3;i++)box(SAND,-15-i,15+i*2,30+i*2,2);
        shape(GOLD,-8,-24,-4,-19,0,-25,4,-19,8,-24,6,-14,-6,-14);
        gem(RED,0,-15,6);gem(RED,0,-5,5);
        pen(BONE,200,.78,-6,-16,5,-16);
    }
    static void plaza(){
        oval(SHADOW,0,16,24,6,1);
        oval(SAND,0,13,24,6,1);
        oval(BLUE,0,13,21,4.2,.6);
        for(int x:new int[]{-15,-10,10,15})pen(BONE,215,.6,x-2,13,x+2,14);
        box(SHADOW,-9,11,18,3);
        box(SAND,-6,5,12,6);
        hatch(1,5,5,6,1.4);
        box(GOLD,-8,3,16,2);
        shape(TEAL,-6,3,-4,-3,-6,-10,1,-11,5,-6,4,2,1,3,0,-3,-2,3);
        shape(BLUE,-4,-11,-4,-17,2,-18,4,-12);
        shape(GOLD,-7,-16,-4,-21,1,-22,4,-19,6,-18,5,-17);
        spot(INK,248,1,-14,.85);
        ink(2.2,9,4,13,-16);
        shape(SAND,4,-5,10,-10,12,-7,4,-2);
        shape(TEAL,4,-16,10,-19,18,-16,21,-12,15,-14,9,-16);
        hatch(-4,-9,4,6,1.4);
        for(int s:new int[]{-1,1}){
            arcs(TEAL,220,1,s*12,12,5,10,PI,2*PI);
            arcs(BONE,200,.8,s*12,12,4,9,PI,2*PI);
            spot(BONE,250,s*17,13,1.3);
        }
    }
    static void train(){
        cabin(-13,10,.95,TEAL);
        smoke(9,-15);
        box(SHADOW,-19,9,44,5);
        box(RUST,-16,-7,14,16);
        box(BONE,-13,-5,8,7);
        ink(.8,-9,-5,-9,2);
        box(TEAL,-18,-10,18,3);
        shape(SHADOW,7,0,7,-9,5,-12,5,-14,15,-14,15,-12,13,-9,13,0);
        box(TEAL,-2,-2,20,11);
        for(int i=0;i<18;i+=4)pen(BONE,135,.54,i,-1,i,8);
        oval(SHADOW,18,4,6,6,.83);oval(GOLD,18,4,3.5,3.5,.9);spot(BONE,255,17.4,3.1,1.5);
        for(int x:new int[]{-12,0,12,20}){
            double r=x==20?3.5:5.2;
            oval(INK,x,14,r,r,.8);oval(GOLD,x,14,r*.61,r*.61,.5);spot(INK,255,x,14,1.4);
        }
        pen(BONE,255,.82,-12,14,11,14);
        ink(1,-27,20,29,20);
    }
    static void warehouse(){
        var old=g.getTransform();
        g.translate(-4,15);g.scale(1.7,1.52);cabin(0,0,1,RUST);g.setTransform(old);
        box(SHADOW,-20,-3,19,17);
        for(int k=-18;k<0;k+=3)pen(GOLD,155,.59,k,-3,k,13);
        ink(1.24,-10,-3,-10,13);
        crate(17,18,1.22);crate(29,17,.94);crate(22,4,.83);crate(-18,20,.78);
    }
    static void foundry(){
        smoke(-16,-16);smoke(1,-10);
        chimney(-19,-14,30);chimney(-2,-8,21);
        cabin(12,13,1.05,SHADOW);
        shape(RUST,-18,17,-18,7,-13,0,-1,0,4,7,4,17);
        box(GOLD,-16,-2,17,3);
        shape(INK,-15,16,-14,8,-10,4,-5,4,0,8,1,16);
        patch(0xf4792a,255,-13,15,-11,8,-9,11,-7,5,-5,10,-3,8,-2,15);
        patch(0xffeb88,255,-10,15,-7,9,-5,15);
        for(int i=0;i<4;i++)box(SHADOW,8+i*4,15-i,4,3);
        gravel(-24,17,8);
    }
    static void barracks(){
        cabin(-10,14,1.08,RUST);flag(-16,-10,RED);flag(15,-8,RED);
        for(int s:new int[]{-1,1}){
            ink(3,s*13,18,-s*12,-8);
            pen(GOLD,235,1.4,s*13,18,-s*12,-8);
            shape(TEAL,s*5,-14,s*13,-12,s*19,-4,s*19,-1,s*11,-8);
        }
        shape(BONE,-11,-5,0,-8,11,-5,10,9,0,20,-10,9);
        shape(RED,-9,-3,0,-6,9,-3,8,8,0,17,-8,8);
        patch(INK,73,0,-6,9,-3,8,8,0,17);
        gem(GOLD,0,12,15);
    }
    static void laboratory(){
        cabin(-10,13,1,TEAL);
        box(SAND,9,-8,12,20);hatch(14,-6,6,16,1.6);
        shape(TEAL,5,-7,14,-23,24,-7);
        pen(BONE,180,.7,9,-9,14,-19);
        box(SHADOW,12,-3,4,8);
        shape(BONE,-5,-12,5,-12,4,-4,14,13,12,18,-12,18,-14,13,-4,-4);
        shape(0x578f75,-6,3,6,3,12,13,11,16,-11,16,-12,13);
        box(GOLD,-6,-15,12,3);
        for(int b=0;b<6;b++)spot(BONE,218,rand(-6,6),rand(5,14),rand(.6,1.4));
        for(int b=0;b<4;b++)oval(TEAL,-2+b*2,-18-rand(0,6),1,1,.47);
        gem(0x895d7d,18,19,12);gem(0x895d7d,24,17,18);
    }
    static void power(){
        chimney(-22,-12,23);smoke(-19,-14);
        cabin(8,12,1.14,TEAL);
        for(int i=0;i<9;i++){
            var old=g.getTransform();g.translate(-6,5);g.rotate(i*2*PI/9);
            box(SHADOW,-2,-16,4,6);
            g.setTransform(old);
        }
        oval(TEAL,-6,5,13,13,.85);oval(INK,-6,5,10,10,.65);
        bolt(0xffd25c,-6,5,1.38);
        pen(INK,215,.66,12,-16,27,-10,27,15);
        ink(1,23,-7,31,-7);
    }
    static void mine(){
        rock(-21,15,13,25);rock(15,15,16,24);rock(6,14,19,36);
        shape(SHADOW,-20,14,-17,-5,-8,-12,7,-11,16,-4,21,14);
        shape(0x271912,-12,14,-11,-3,0,-9,11,-3,12,14);
        for(int s:new int[]{-1,1}){
            box(GOLD,13*s-2,-7,4,22);
            pen(INK,138,.6,13*s,-6,13*s+.7,13);
            pen(INK,222,1.47,s*5,10,s*13,22);
            gem(TEAL,s*22,16,13);gem(BLUE,s*26,15,9);
        }
        box(GOLD,-17,-9,34,4);
        ink(.59,-13,-7,14,-7);
        for(int i=0;i<4;i++)ink(.86,-6-i*2,11+i*3,6+i*2,11+i*3);
        ink(.8,0,-5,0,-2);box(BONE,-2,-2,4,5);
        spot(0xffb52c,95,0,1,5);
    }
    static void symbols(){
        // Selection loop, label wash, locator pennant, power, check, skull, and close glow.
        for(int i=0;i<3;i++)arcs(RED,185,.88,46,28,37+i,24+i*.48,.18*i,6.32-.09*i);
        for(int j=0;j<20;j++)pen(0xf8d995,80,rand(2,5),rand(94,103),rand(5,9),rand(171,181),rand(5,9));
        g.translate(92,14);
        ink(1.8,4,19,4,2);
        shape(0xc43120,4,2,11,1,17,3,14,6,17,10,11,8,4,9);
        pen(BONE,185,.7,6,3,12,2);
        oval(GOLD,4,1.8,1.6,1.6,.6);
        bolt(0xf3b932,27,10,1.12);
        pen(BONE,220,4.2,39,10,44,15,52,4);
        pen(0x215745,250,2.7,39,10,44,15,52,4);
        shape(BONE,57,9,58,5,61,3,66,3,69,6,69,11,66,13,66,16,60,16,60,13,57,12);
        for(int x:new int[]{60,66})spot(INK,250,x,9,1.86);
        ink(.76,62,14,62,16);ink(.76,64,14,64,16);spot(INK,220,63,12,1);
        arcs(BONE,230,1.2,81,10,8,8,0,6.3);
    }
    static void sprites(){
        canvas(184,336);
        Runnable[] draw={MapArt::plaza,MapArt::train,()->{
            cabin(1,4,1.12,TEAL);cabin(-14,17,1.04,RUST);cabin(15,19,1,TEAL);
        },MapArt::foundry,MapArt::warehouse,MapArt::barracks,MapArt::laboratory,
            MapArt::power,MapArt::hall,MapArt::mine};
        for(int i=0;i<draw.length;i++){
            var old=g.getTransform();
            g.translate(i%2*92+46,i/2*56+28);
            g.setClip(-45,-27,90,54);
            ground();draw[i].run();
            g.setTransform(old);g.setClip(null);
        }
        g.translate(0,280);symbols();
    }
    static void save(String name)throws IOException{
        g.dispose();
        // Fine paper grain and coarser uneven colour of the underlying wash.
        for(int y=0;y<image.getHeight();y++)for(int x=0;x<image.getWidth();x++){
            int col=image.getRGB(x,y);
            if((col>>>24)==0)continue;
            int n=(int)(rand(-7,7)+rand(-3,3)+sin(x*.07+y*.23)*1.44+cos(x*.19-y*.11)*1.23);
            int c=col&0xff000000;
            for(int k=0;k<24;k+=8)c|=max(0,min(255,((col>>k)&255)+n))<<k;
            image.setRGB(x,y,c);
        }
        Files.createDirectories(OUT);
        ImageIO.write(image,"png",OUT.resolve(name+".png").toFile());
    }
    public static void main(String[] args)throws IOException{
        parchment();save("city_parchment");
        sprites();save("city_symbols");
    }
}
