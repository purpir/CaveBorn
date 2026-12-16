// Run from the repository root with java -Djava.awt.headless=true tools/miners_city/SpawnEggArt.java
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.*;
import javax.imageio.ImageIO;

/** Original 16 px shells with a small badge or face in each city mob's palette. */
public class SpawnEggArt {
    private static final Path ASSETS=Path.of("src/main/resources/assets/caveborn");
    private static final String[] SHELL={
        "......####......",
        ".....#hhlm#.....",
        "....#hhllmm#....",
        "...#hhlammms#...",
        "...#lllaamms#...",
        "..#hlmmmmmmss#..",
        "..#llmmmmmmss#..",
        ".#hlmmmmmmmsss#.",
        ".#llmmmmmmmsss#.",
        ".#lmmmmmmmmsas#.",
        ".#lammmmmmmass#.",
        ".#mammmmmmssss#.",
        "..#mmmaaassss#..",
        "...#mmmassss#...",
        "....########....",
        "................"
    };

    private static int shade(int rgb,double amount) {
        int out=0xff000000;
        for(int i=0;i<24;i+=8) {
            int v=(rgb>>i)&255;
            out|=((int)(amount>0?v+(255-v)*amount:v*(1+amount)))<<i;
        }
        return out;
    }

    // a = trim, * = luminous detail, + = glint, # = outline
    private static void egg(String id,int base,int trim,int light,String badge) throws IOException {
        var image=new BufferedImage(16,16,BufferedImage.TYPE_INT_ARGB);
        String[] glyph=badge.split("/");
        if(glyph.length!=7) throw new IllegalArgumentException(id);
        for(int y=0;y<16;y++) for(int x=0;x<16;x++) {
            char pixel=SHELL[y].charAt(x);
            if(x>=4 && x<12 && y>=5 && y<12) {
                char detail=glyph[y-5].charAt(x-4);
                if(detail!='.') pixel=detail;
            }
            int rgb=switch(pixel) {
                case '#' -> 0xff141320;
                case 's' -> shade(base,-.42);
                case 'm' -> shade(base,0);
                case 'l' -> shade(base,.25);
                case 'h' -> shade(base,.62);
                case 'a' -> shade(trim,x>9 || y>11?-.19:0);
                case '*' -> shade(light,0);
                case '+' -> shade(light,.66);
                default -> 0;
            };
            image.setRGB(x,y,rgb);
        }
        String name=id+"_spawn_egg";
        ImageIO.write(image,"png",ASSETS.resolve("textures/item/"+name+".png").toFile());
        Files.writeString(ASSETS.resolve("models/item/"+name+".json"),"""
            {
              "parent": "minecraft:item/generated",
              "textures": {
                "layer0": "caveborn:item/%s"
              }
            }
            """.formatted(name));
        Files.writeString(ASSETS.resolve("items/"+name+".json"),"""
            {
              "model": {
                "type": "minecraft:model",
                "model": "caveborn:item/%s"
              }
            }
            """.formatted(name));
    }

    public static void main(String[] args) throws IOException {
        egg("lost_miner",0x38536b,0xe88d3d,0xffdb70,
            ".aa##aa./aa#+*#aa/aaa##aaa/########/.#*##*#./..####../..a##a..");
        egg("powder_miner",0xa53536,0xfc643d,0xffda73,
            "....+*../...#..*./..#...../.a#a#aa./.++++++./.a#a#aa./.a#a#aa.");
        egg("cave_stalker",0x223447,0x33797d,0x74ffec,
            ".a....a./.#....#./########/#+*##*+#/.######./..+..+../........");
        egg("rust_automaton",0xb06133,0x8e9da8,0xffd961,
            "..aaaa../.a####a./a##**##a/a#*++*#a/a##**##a/.a####a./..aaaa..");
        egg("blighted_miner",0x566540,0x92be4d,0xd7ff60,
            "..a..*../.aa##aa./a##**##a/###aa###/#**##**#/.#a##a#./..#**#..");
        egg("gear_spider",0x4b5062,0xd87e3a,0xff4933,
            "a..aa..a/.a####a./##*##*##/#*####*#/a######a/.a*..*a./a......a");
        egg("warehouse_warden",0x273b4d,0xe79145,0xff5338,
            "...aa.../.aa++aa./a######a/a##**##a/.a#**#a./..a##a../...aa...");
        egg("mad_engineer",0xddd8bb,0xf2a640,0x54f6ec,
            "a......a/.aa..aa./a##aa##a/a+*##*+a/.aa##aa./..####../...aa...");
        egg("deep_borer",0x676772,0xe08b41,0xffda63,
            "aaaaaaaa/.#****#./.aaaaaa./..#++#../..aaaa../...##.../...**...");
        egg("miner_king",0x583880,0xffbe40,0xee8dff,
            "...**.../+..aa..+/aa.aa.aa/aaaaaaaa/.aa**aa./.aaaaaa./..####..");
        egg("miner_resident",0xc78242,0x366572,0xffee8d,
            "..aaaa../.aa##aa./aa#+*#aa/aaa##aaa/......../.+#..#+./...aa...");
        egg("city_trader",0x724da1,0xfebb58,0x50eac4,
            "...aa.../..a++a../.a****a./.a****a./..a**a../...aa.../........");
        egg("city_smith",0x613a32,0x9ca6b1,0xffbb4a,
            "....*.../..*...+./++++++++/.aaaaaa./...aa.../..aaaa../.######.");
        egg("city_engineer",0x237580,0xe49643,0x92f2ff,
            ".aaaaaa./########/a+*aa*+a/a**##**a/.aa..aa./...##.../........");
    }
}
