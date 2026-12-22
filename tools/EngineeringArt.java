import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

// Run from the project root using java tools/EngineeringArt.java.
public class EngineeringArt {
    static BufferedImage img;
    static Graphics2D g;
    static final int K=0x111823,D=0x253442,S=0x465b68,L=0x81999f,W=0xd9f4ed,
        C=0xa74d2d,O=0xf28c3d,Y=0xffdb79,T=0x1fb8b1,A=0x91fff1,B=0x285e78;
    static void start(int w,int h) {
        img=new BufferedImage(w,h,2);
        g=img.createGraphics();
    }
    static void r(int x,int y,int w,int h,int color) {
        g.setColor(new Color(color));g.fillRect(x,y,w,h);
    }
    static void plate(int x,int y,int w,int h,int color,int light) {
        r(x,y,w,h,K);r(x+1,y+1,w-2,h-2,color);r(x+1,y+1,w-2,1,light);
        r(x+1,y+1,1,h-2,light);
    }
    static void dot(int x,int y,int radius,int color) {
        for(int i=-radius;i<=radius;i++) for(int j=-radius;j<=radius;j++)
            if(i*i+j*j<=radius*radius)r(x+i,y+j,1,1,color);
    }
    static void hub(int x,int y,int radius,int a,int b) {
        dot(x,y,radius,K);dot(x,y,radius-1,a);dot(x,y,radius-3,b);
        r(x-1,y-2,2,2,W);
    }
    static void gear(int x,int y,int n,int a,int b) {
        for(int i=0;i<8;i++){
            double angle=i*Math.PI/4;
            int dx=(int)Math.round(n*Math.cos(angle)),dy=(int)Math.round(n*Math.sin(angle));
            plate(x+dx-2,y+dy-2,5,5,a,b);
        }
        dot(x,y,n,K);dot(x,y,n-1,b);dot(x,y,n-2,a);dot(x,y,n-4,K);
    }
    static void save(String path) throws Exception {
        g.dispose();
        File file=new File("src/main/resources/assets/caveborn/textures/"+path+".png");
        file.getParentFile().mkdirs(); ImageIO.write(img,"png",file);
    }
    static void chassis() {
        plate(1,11,14,9,S,L);plate(5,17,6,9,C,O);
        for(int y=19;y<25;y+=2) r(6,y,4,1,D);
        plate(9,8,13,13,S,L);plate(11,10,9,9,C,O);
        hub(15,14,4,B,T);
    }
    static void gun(String name) throws Exception {
        start(32,32);
        g.rotate(-Math.PI/4,16,16);
        switch(name) {
            case "mechanical_hammer" -> {
                plate(-1,13,25,6,S,L);
                for(int i=1;i<13;i+=3) plate(i,12,4,8,C,O);
                plate(16,6,12,20,S,L);
                for(int y:new int[]{4,22})plate(14,y,16,6,L,W);
                plate(15,10,14,12,C,O);hub(22,16,5,D,A);
            }
            case "pneumatic_glove" -> {
                plate(2,8,21,16,D,L);plate(3,6,7,20,C,O);
                for(int i=0;i<4;i++)plate(17,5+i*5,12,6,S,W);
                plate(10,9,13,13,C,O);hub(16,15,5,B,T);
                plate(14,20,10,6,S,L);
            }
            case "chain_blade" -> {
                plate(-2,14,20,5,C,O);plate(10,9,4,15,S,W);
                for(int i=13;i<=30;i++) {
                    int h=Math.min(5,(33-i)/2);
                    r(i,16-h,1,2*h+1,K);r(i,17-h,1,2*h-1,L);r(i,16,1,h,W);
                    if (i%3==0)r(i,11,2,3,O);
                }
                for(int i=0;i<4;i++)plate(i*3,16+(i%2)*2,5,4,S,W);
                hub(12,16,4,C,Y);
            }
            case "circular_saw" -> {
                gear(21,15,10,L,W);dot(21,15,6,S);
                plate(0,12,14,10,C,Y);plate(3,14,7,6,K,D);
                plate(10,13,14,7,C,O);hub(21,15,4,C,Y);
            }
            case "gravity_gun" -> {
                chassis();hub(24,14,6,0x743cbe,0xe29fff);
                for(int y:new int[]{5,19}) {
                    plate(16,y,14,5,S,W);plate(26,y==5 ? 7 : 16,5,6,C,O);
                    r(28,y==5 ? 11 : 17,3,1,A);
                }
            }
            case "titanium_minigun" -> {
                for(int y=8;y<=18;y+=5)plate(16,y,17,5,S,W);
                plate(25,7,4,17,C,O);plate(18,7,4,17,L,W);
                chassis();plate(12,18,8,9,D,S);
                for(int i=13;i<20;i+=2)r(i,21,1,5,Y);
            }
            case "tesla_gun" -> {
                chassis();plate(18,12,14,5,B,A);
                for(int i=18;i<=26;i+=4)plate(i,6+(i-18)/2,4,17-i+18,C,Y);
                hub(30,14,4,T,A);r(18,13,10,2,A);
            }
            case "railgun" -> {
                chassis();plate(10,5,10,4,S,W);plate(17,4,5,6,C,O);
                plate(17,10,18,10,D,L);r(18,14,17,2,A);
                for(int y:new int[]{9,17})plate(22,y,11,4,S,W);
                r(24,11,6,1,T);r(24,19,6,1,T);
            }
        }
        save("item/"+name);
    }
    public static void main(String[] args) throws Exception {
        // Separate swatches for machined steel, blued recesses, copper, grips and luminous inlays.
        start(1024,256);
        var noise=new java.util.Random(64363);
        int[] metals={0x101725,0x263344,0x42566c,0x708597,0xa9bbc5,0xe3f3f5,
            0x712e24,0xad4521,0xe57628,0xffbc53,0xffdf8d,0x392937,0x5d4143,0x157387,0x28d9e3,0xc0ffff,
            0x47227f,0x9b54fc,0xeacaff,0x31538a,0x508aff,0x9edcff,0xe5411f,0xff7844,
            0xffcd38,0xf5ffff,0xc285ff,0xff6457,0x4efffa,0xb7ff47,0x435262,0x20232b};
        for(int i=0;i<metals.length;i++)for(int x=0;x<128;x++)for(int y=0;y<64;y++) {
            var c=new Color(metals[i]);
            int d=noise.nextInt(14)-6+(int)(4*Math.sin(y*1.35));
            if(noise.nextInt(55)==0)d+=20;
            r((i%8)*128+x,(i/8)*64+y,1,1,new Color(Math.clamp(c.getRed()+d,0,255),
                Math.clamp(c.getGreen()+d,0,255),Math.clamp(c.getBlue()+d,0,255)).getRGB());
        }
        save("entity/engineering");
        for(String name:"mechanical_hammer gravity_gun chain_blade titanium_minigun pneumatic_glove tesla_gun circular_saw railgun".split(" "))gun(name);
        start(32,32);gear(16,16,11,S,W);dot(16,16,6,O);dot(16,16,5,K);
        for(int i=13;i<=19;i++)for(int j=13;j<=19;j++)img.setRGB(i,j,0);
        save("item/titanium_gear");
        start(32,32);gear(16,16,11,C,O);hub(16,16,9,S,B);hub(16,16,6,T,A);
        for(int x:new int[]{6,24})r(x,13,2,7,Y);
        save("item/machine_core");
        int idx=0;
        for(String id:new String[]{"cooling","power","speed","piercing"}) {
            start(32,32);plate(5,6,22,21,S,L);
            for(int i=7;i<=24;i+=4){plate(i,3,3,5,C,Y);plate(i,25,3,5,C,Y);}
            plate(7,8,18,17,D,K);
            int color=new int[]{A,0xff7553,Y,0xcf99ff}[idx];
            for(int i=0;i<=10;i++) {
                switch(idx) {
                    case 0 -> {r(15,11+i,2,2,color);r(10+i,15,2,2,color);r(11+i,11+i,1,1,color);r(21-i,11+i,1,1,color);}
                    case 1 -> r(10+i,12+Math.abs(i-5),2,7-Math.abs(i-5),color);
                    case 2 -> {r(10+5-Math.abs(i-5),11+i,3,1,color);r(16+5-Math.abs(i-5),11+i,3,1,color);}
                    default -> { r(15,11+i,2,2,color); r(10+i,11+Math.abs(i-5),2,2,color);r(10+i,20,2,1,L);}
                }
            }
            save("item/"+id+"_module");idx++;
        }
        start(32,32);plate(4,23,24,6,S,L);plate(7,20,18,6,C,Y);
        for(int y=2;y<=22;y++) {
            int w=Math.min(8,Math.min(y-2,22-y));
            r(16-w,y,1+2*w,1,K);
            if(w>0) { r(17-w,y,w,1,T);r(16,y,w,1,B);r(16,y,1,1,A); }
        }
        r(12,10,2,6,W);r(12,24,8,2,A);save("item/repair_crystal");
        start(32,32);plate(0,0,32,32,D,L);
        for(int i=3;i<32;i+=5)r(i,2,1,28,S);save("block/bench_bottom");
        start(32,32);plate(0,0,32,32,D,S);
        for(int x:new int[]{1,26}) {plate(x,0,5,32,C,O);r(x+2,6,2,2,W);r(x+2,26,2,2,W);}
        plate(0,0,32,5,L,W);plate(6,6,20,8,S,L);r(8,9,16,3,K);r(9,9,9,2,A);r(21,9,2,2,O);
        for(int y=15;y<29;y+=7) {plate(6,y,20,7,D,S);r(12,y+2,8,2,L);}
        plate(0,28,32,4,D,L);save("block/bench_side");
        start(32,32);plate(0,0,32,32,S,W);plate(2,2,28,28,D,K);
        for(int i=4;i<29;i+=4){r(3,i,26,1,B);r(i,3,1,26,B);}
        gear(16,16,9,C,Y);hub(16,16,5,B,A);
        for(int x:new int[]{1,26})for(int y:new int[]{1,26})plate(x,y,5,5,S,W);
        save("block/bench_top");
    }
}
