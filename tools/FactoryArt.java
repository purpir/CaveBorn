import java.awt.image.BufferedImage;
import java.nio.file.*;
import javax.imageio.ImageIO;
import java.util.StringJoiner;

/** Run java tools/FactoryArt.java from the project root to rebuild the factory's pixel tiles. */
class FactoryArt {
    static Path assets=Path.of("src/main/resources/assets/caveborn");
    static final int ink=0x141923, steel=0x434d5b, light=0x8393a2, gold=0xffb636,
        cyan=0x59eddc, white=0xfff5dc, red=0xff5345, green=0x87ed5a;
    static final int[] colors={red,gold,green,0x459bf4,0xc979ff};
    static BufferedImage img;
    static void rect(int x,int y,int w,int h,int c) {
        for(int i=x;i<x+w;i++) for(int j=y;j<y+h;j++) img.setRGB(i,j,c);
    }
    static void save(String name) throws Exception {
        ImageIO.write(img,"png",assets.resolve("textures/block/"+name+".png").toFile());
    }
    static void belt(boolean checkpoint,boolean live) throws Exception {
        int n=live?8:1;
        img=new BufferedImage(16,16*n,BufferedImage.TYPE_INT_RGB);
        for(int f=0;f<n;f++) for(int y=0;y<16;y++) {
            int v=(y+f)%8;
            for(int x=0;x<16;x++) {
                int d=Math.min(x,15-x);
                int c=switch(d) {
                    case 0 -> checkpoint?0xc77719:0x546171;
                    case 1 -> (y%8==2)?ink:checkpoint?gold:0xabc0c5;
                    default -> v==0 ? 0x303443 : v==7 ? 0x080b12 : 0x151925;
                };
                if(d>=3 && v>=7-d && v<=9-d || d>=6 && v>=2 && v<=5)
                    c=checkpoint?gold:live?white:0x778497;
                img.setRGB(x,y+16*f,c);
            }
        }
        save((checkpoint?"checkpoint":"conveyor")+(live?"_on":""));
    }
    static void glyph(String s,int c) {
        String[] rows=s.split("/");
        int x0=8-rows[0].length(),y0=8-rows.length;
        for(int y=0;y<rows.length;y++) for(int x=0;x<rows[y].length();x++)
            if(rows[y].charAt(x)=='1') rect(x0+2*x,y0+2*y,2,2,c);
    }
    static void tile(int id) throws Exception {
        img=new BufferedImage(16,16,BufferedImage.TYPE_INT_RGB);
        rect(0,0,16,16,ink); rect(1,1,14,14,light); rect(1,2,14,13,steel); rect(2,2,12,12,0x202939);
        if(id<=9) glyph(new String[]{"111/101/101/101/111","010/110/010/010/111","111/001/111/100/111",
            "111/001/111/001/111","101/101/111/001/001","111/100/111/001/111","111/100/111/101/111",
            "111/001/010/010/010","111/101/111/101/111","111/101/111/001/111"}[id],cyan);
        if(id==10) rect(2,2,12,12,0x899aa4);
        if(id==11) { rect(2,2,12,12,gold); rect(4,4,8,8,0xfff9ad); }
        if(id==12) rect(3,3,10,10,0x44333b);
        if(id==13) { rect(1,1,14,14,ink); for(int i=0;i<3;i++) rect(3,3+i*4,10,2,steel); }
        if(id==14 || id==25) glyph("01110/10001/10101/10001/01110",id==14?gold:red);
        if(id==15) glyph("00100/11111/10101/11111/01010",cyan);
        if(id==16 || id==17) {
            rect(2,2,12,12,id==16?0x9f4d28:0x308946);
            glyph("11111/11011/10101/11011/11111",id==16?0xf9ac56:green);
        }
        if(id>=18 && id<=21) glyph(new String[]{"00100/01110/11111/00100/00100","00100/00010/11111/00010/00100",
            "00100/00100/11111/01110/00100","00100/01000/11111/01000/00100"}[id-18],gold);
        if(id==22 || id==23) for(int i=0;i<10;i++) rect(2+i,id==22?11-i:i+2,3,3,cyan);
        if(id==24) glyph("10100/01010/00101/01010/10100",red);
        if(id>=26 && id<=30) { rect(2,2,12,12,colors[id-26]); rect(4,4,8,1,white); }
        if(id==31) glyph("10000/11100/11111/11100/10000",green);
        if(id>=32 && id<48) {
            if((id&1)!=0) rect(6,0,4,8,cyan);
            if((id&2)!=0) rect(8,6,8,4,cyan);
            if((id&4)!=0) rect(6,8,4,8,cyan);
            if((id&8)!=0) rect(0,6,8,4,cyan);
            rect(5,5,6,6,gold); rect(7,7,2,2,ink);
        }
        if(id==48) glyph("11111/11110/11111/10000/10000",red);
        if(id==49) glyph("01010/01100/00100/01010/10001",red);
        if(id>=50 && id<=53) { int w=(id-49)*2+4; rect(8-w/2,5,w,6,colors[id-50]); }
        if(id==54) glyph("10001/01010/00100/01010/10001",red);
        if(id==55) glyph("00100/01110/11111/01110/00100",red);
        if(id==56) glyph("01111/10000/01110/00001/11110",green);
        if(id==57) glyph("11111/10000/11110/10000/10000",red);
        if(id==58) glyph("00100/00100/11111/00100/00100",cyan);
        if(id==59) glyph("01110/10001/00110/00000/00100",gold);
        String name="factory/t"+id;
        save(name);
        Files.writeString(assets.resolve("models/block/"+name+".json"),
            "{\"parent\":\"minecraft:block/cube_all\",\"textures\":{\"all\":\"caveborn:block/"+name+"\"}}\n");
    }
    public static void main(String[] args) throws Exception {
        Files.createDirectories(assets.resolve("textures/block/factory"));
        Files.createDirectories(assets.resolve("models/block/factory"));
        for(boolean live:new boolean[]{false,true}) for(boolean yellow:new boolean[]{false,true}) belt(yellow,live);
        var variants=new StringJoiner(",\n","{\n  \"variants\": {\n","\n  }\n}\n");
        for(int i=0;i<=72;i++) {
            if(i<=59) tile(i);
            variants.add("    \"symbol="+i+"\": {\"model\": \"caveborn:block/factory/t"+(i>=59?31:i)+"\"}");
        }
        Files.writeString(assets.resolve("blockstates/factory_tile.json"),variants.toString());
    }
}
