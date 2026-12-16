import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Random;
import javax.imageio.ImageIO;

// Run java tools/bestiary/BookArt.java from the project root to rebuild the GUI skin.
public class BookArt {
    static final int W = 524, H = 328;
    static final BufferedImage img = new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB);
    static final Random random = new Random(87);

    static int tone(int rgb, int d) {
        return Math.clamp((rgb >> 16 & 255) + d, 0, 255) << 16 |
            Math.clamp((rgb >> 8 & 255) + d, 0, 255) << 8 | Math.clamp((rgb & 255) + d, 0, 255);
    }

    static void dot(int x, int y, int c) {
        img.setRGB(x, y, 0xff000000 | c);
        img.setRGB(W-1-x, y, 0xff000000 | c);
    }

    static void corner(int x, int y, int c) {
        dot(x,y,c);
        dot(x,H-1-y,c);
    }

    public static void main(String[] args) throws Exception {
        for (int x=0; x<W/2; x++) {
            int fold = W/2-1-x;
            int edge = Math.max(0,8-x);
            for (int y=0; y<H; y++) {
                int rim=Math.min(y,H-1-y);
                int depth=Math.min(rim, Math.min(x,(rim+x-6)*2/3));
                if (rim+x<6) continue;
                int leather = switch (depth) {
                    case 0,1 -> 0x28171b;
                    case 2 -> 0x773c2b;
                    case 3 -> 0xAE6342;
                    case 5 -> 0x46221e;
                    default -> 0x653125;
                };
                if (depth==6 && (x+y)%5>1) leather=0xb67944;
                dot(x,y,tone(leather, random.nextInt(13)-6));
            }
            if (edge>0) continue;
            int curve=(int)(6*Math.exp(-fold/13.)+4*Math.exp(-(x-10)/22.));
            for (int layer=3; layer>=0; layer--) {
                int inset=13-layer;
                if(x<inset) continue;
                int start=9+curve+layer;
                int end=308+curve+layer*2;
                for(int y=start;y<=end;y++) {
                    int rim=Math.min(y-start,end-y);
                    int d=Math.min(x-inset,rim);
                    int color;
                    if(layer!=0) color=d==0 ? 0x93633b : 0xe7be82;
                    else {
                        double clouds=Math.sin(x*.075+y*.05)+Math.cos(y*.11-x*.04)+Math.sin(y*.19+x*.11);
                        int grain=random.nextInt(6)-3+(int)(clouds*1.1)-(random.nextInt(110)==0?10:0);
                        int shading=(int)(17*Math.exp(-d/6.) + 52*Math.exp(-fold/6.));
                        color=tone(0xf9eac5,grain-shading);
                        if(d==0) color=0xab7742;
                        if(d==1) color=0xffefbf;
                        if(fold<2) color=fold==0?0x673f27:0x9d703d;
                        if(fold==3) color=0xe7c285;
                    }
                    dot(x,y,color);
                }
            }
        }
        // Brass book corners, embossed rivets and inner corner flourishes.
        for(int x=1;x<29;x++) for(int y=1;y<29;y++) {
            int sum=x+y, v=Math.min(x,y);
            if(sum>=7 && sum<30 && (v<8 || sum<18)) {
                int c=switch(v) {
                    case 1,7 -> 0x45231a;
                    case 2 -> 0xffdb74;
                    case 3,6 -> 0xcc8232;
                    default -> 0xf1ad47;
                };
                if(sum>=28) c=0x5d321d;
                corner(x,y,c);
            }
            if(Math.abs(x-6)+Math.abs(y-6)<3) corner(x,y,0x784327);
        }
        corner(6,5,0xffffa1);
        for(int y=37;y<=286;y+=41) {
            for(int i=0;i<7;i++) {
                dot(261-i,y+1,0x734522);
                dot(261-i,y,0xc99054);
                dot(261-i,y-1,0xf7cd89);
                if (i>=5) dot(261-i,y-2,0x66412a);
            }
        }
        ImageIO.write(img,"png",new File("src/main/resources/assets/caveborn/textures/gui/bestiary_spread.png"));
    }
}
