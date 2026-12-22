package ru.purpir.client.render.engineering;

import net.minecraft.item.Item;
import static ru.purpir.engineering.Engineering.*;
import static ru.purpir.client.render.engineering.Rig.*;

/** Origin at the trigger hand. The muzzle points down -Z. */
final class WeaponParts {
    private static final int[] SIDES={-1,1};
    private final Builder b=new Builder(),r=new Builder();
    final Rig frame,moving;
    final float y,z;

    WeaponParts(Item item) {
        float py=4,pz=0;
        if (item==HAMMER) { hammer(); py=15; }
        else if (item==CHAIN) { blade(); py=6; }
        else if (item==FIST) { glove(); py=0; }
        else if (item==CRYSTAL) { crystal(); py=3; }
        else if (item==GEAR || item==CORE) { gear(item==CORE); py=0; }
        else if (MODULES.contains(item)) { chip(MODULES.indexOf(item)); py=0; }
        else {
            stock(item==MINI || item==RAIL);
            if (item==SAW) { saw(); pz=-13; }
            if (item==MINI) barrels();
            if (item==RAIL) rail();
            if (item==GRAVITY) { gravity(); pz=-15; }
            if (item==TESLA) { tesla(); pz=-16; }
        }
        frame=b.bake();moving=r.bake();y=py;z=pz;
    }

    private void stock(boolean longStock) {
        b.tilt(LEATHER,0,-.4,.4,2.4,7,2.9,-.21);
        for(int i=0;i<5;i++) b.tilt(WRAP,0,i-2,.75-i*.21,2.7,.45,3.05,-.21);
        b.b(BRASS,0,-3.6,1,2.9,.9,3.1);
        b.b(BLACK,0,-1,-2.5,1.3,.55,3.4);
        b.tilt(STEEL,0,.4,-4,1.2,3,.6,-.22);
        b.b(GOLD,0,1,-1.7,.7,1.8,.7);
        b.b(DARK,0,4,-1,5,5,9);
        b.b(STEEL,0,6.6,-1,4.6,.6,8.5);
        b.b(COPPER,0,4,-5.35,5.7,5.7,1);
        b.b(BLACK,0,4,3.65,4.5,4.3,.65);
        b.b(BRASS,0,4,4,3.7,3.5,.4);
        b.b(DARK,0,4,4.25,2.75,2.7,.25);
        b.l(ICE,0,4,4.42,1.9,.5,.18);
        for(int s:SIDES) {
            b.b(BLUE,s*2.52,4,-1,.42,4,7.3);
            b.b(BRASS,s*2.79,4,-.1,.38,3.8,4.6);
            b.hub(BLACK,s*3,4,0,1.68,.46);
            b.hub(STEEL,s*3.24,4,0,1.25,.25);
            b.l(ICE,s*3.42,4,0,.16,1.35,1.35);
            for (int j=0;j<3;j++) b.tilt(BLACK,s*2.8,4,-2.8-j*.7,.35,2.55,.37,-.3);
            for(int j:SIDES) b.b(EDGE,s*2.86,4+j*1.35,2.28,.32,.5,.5);
        }
        if(longStock) {
            b.b(BLUE,0,4,7,3,2.4,5.7);
            b.b(COPPER,0,4,8.4,3.6,3,2.4);
            b.b(BLACK,0,3.3,10,3.9,5.5,1.3);
            b.b(LEATHER,0,5.5,7.5,3.65,1,4.6);
        }
    }

    private void rail() {
        b.b(BLACK,0,4,-13,4,4.5,15);
        for(int s:SIDES) {
            b.b(STEEL,s*1.55,4,-16,1.8,4.7,20.5);
            b.b(BLUE,s*1.68,4,-16,1.85,3.9,20.8);
            b.b(SILVER,s*1.6,6.45,-16,1.65,.32,20.6);
            b.b(BLACK,s*2.64,4,-16,.34,2,20);
            b.l(ICE,s*2.83,4,-16,.16,.76,19);
            b.l(WHITE,s*.56,4,-21,.3,1.25,10);
            for(int j=0;j<5;j++) {
                b.tilt(j==4 ? GOLD : COPPER,s*2.72,4,-7-j*1.6,.66,4.8,.73,-.24);
                b.b(EDGE,s*3.13,5.4,-7.35-j*1.6,.22,.52,.52);
            }
            b.b(DARK,s*1.85,4,-24.5,2.7,6,3);
            b.b(BRASS,s*1.85,4,-23.6,2.95,6.3,.62);
            b.l(ICE,s*1.85,4,-26.1,1.45,3.2,.26);
        }
        b.b(DARK,0,7.45,-1,2.8,1.6,5);
        b.b(STEEL,0,8.65,-1,3,2.5,8);
        for(int s:SIDES)b.b(BLACK,0,8.65,-1+s*3.65,3.75,3.5,1.45);
        b.l(TEAL,0,8.65,3.42,2.7,2.6,.17);
        b.l(WHITE,0,8.65,3.54,.48,1.75,.09);
        b.l(ICE,0,8.65,3.55,1.8,.32,.1);
        r.ring(ICE,0,-17,3.45,.42,.48,true);
        r.ring(WHITE,0,-16,3.3,.23,.22,true);
    }

    private void barrels() {
        b.ring(STEEL,4,-6,3.7,1.6,2.6,false);
        b.ring(BRASS,4,-7.5,3.7,1.2,.8,false);
        b.b(BLACK,0,4,-14,2,2,16);
        b.hub(DARK,0,-1,-7,4.7,7);
        for(int s:SIDES) {
            b.hub(COPPER,s*3.6,-1,-7,4.1,.7);
            b.hub(BLUE,s*4,-1,-7,3.3,.3);
            b.hub(GOLD,s*4.25,-1,-7,1.5,.5);
            b.b(STEEL,s*2,8,0,.7,3,2.5);
        }
        b.b(LEATHER,0,9.5,0,5,1.3,2.4);
        for(int i=0;i<6;i++) {
            double a=i*Math.PI/3,x=Math.sin(a)*2.65,y=Math.cos(a)*2.65;
            r.b(BLUE,x,y,-16,1.82,1.82,18);
            r.b(SILVER,x,y,-24,2.05,2.05,2.3);
            r.b(BLACK,x,y,-25.23,1.28,1.28,.22);
            r.l(FIRE,x,y,-25.36,.63,.63,.08);
            r.b(GOLD,x,y,-11,2,2,.76);
        }
        for(int z:new int[]{-9,-18,-22}) r.ring(z==-18 ? COPPER : DARK,0,z,3.68,1.12,1.6,false);
        r.ring(GOLD,0,-22.9,3.84,.77,.35,false);
        for(int j=0;j<5;j++) {
            b.b(BRASS,-4.42,1-j*.9,-5,1.1,.78,3.5);
            b.b(CREAM,-4.42,1-j*.9,-6.9,.78,.62,.7);
        }
    }

    private void saw() {
        b.b(BLUE,0,4,-7,4,2,5);
        b.b(BLACK,0,8,-2,2.7,3,1.2);
        b.b(WRAP,0,9,-4.2,3,1.3,5.78);
        b.b(DARK,0,8,-6.6,2.7,3,1.2);
        for(int s:SIDES) {
            b.b(COPPER,s*1.7,4,-9,.85,2.5,9);
            b.hub(DARK,s*1.8,4,-13,2.35,1.2);
            b.hub(GOLD,s*2.45,4,-13,1.55,.6);
            b.hub(STEEL,s*2.88,4,-13,.8,.42);
        }
        for(int i=-3;i<=3;i++) {
            double a=i*.29;
            b.tilt(i%2==0?BRASS:COPPER,0,4+8.66*Math.cos(a),-13+8.66*Math.sin(a),3.7,1.15,2.85,a);
        }
        for(int i=0;i<8;i++)r.tilt(STEEL,0,0,0,.9,13.4,2.75,i*Math.PI/8);
        for(int i=0;i<16;i++) {
            double a=i*Math.PI/8;
            r.tilt(i%2==0 ? EDGE : SILVER,0,6.93*Math.cos(a),6.93*Math.sin(a),1.2,2.26,1.88,a+.34);
            for(int s:SIDES)r.tilt(DARK,s*.49,4.8*Math.cos(a),4.8*Math.sin(a),.18,1.64,.52,a+.43);
        }
    }

    private void tesla() {
        b.b(NAVY,0,4,-11,3.25,3.3,11);
        for(int j=0;j<5;j++) {
            b.ring(j%2==0 ? BRASS : COPPER,4,-7-j*1.65,3.12-j*.21,.98,1,false);
            b.ring(ARC,4,-7.82-j*1.65,2.9-j*.21,.52,.52,true);
        }
        for(int s:SIDES) {
            b.b(COPPER,s*3.82,4,-3,1.75,2.8,6.4);
            b.l(SKY,s*3.82,4,-3,1.85,1.6,4.8);
            for(int j=0;j<3;j++)b.b(BLUE,s*3.82,4,-1-j*2,2.3,3.3,.72);
            b.b(STEEL,s*3.8,4,-10,.9,1,11);
            b.b(GOLD,s*3.8,4,-16.2,1.45,1.5,2.2);
            b.l(WHITE,s*3.8,4,-17.5,1,1,.6);
        }
        r.part(SKY,0,0,0,3.2,3.2,3.2,.76,.76,.38,true);
        r.ring(ARC,0,0,2.64,.32,.4,true);
    }

    private void gravity() {
        b.ring(INDIGO,4,-7,4,1.5,3,false);
        b.ring(PURPLE,4,-8.7,4,.86,.54,true);
        for(int i=0;i<3;i++) {
            double a=2*Math.PI*i/3,x=-Math.sin(a),y=Math.cos(a);
            b.part(STEEL,4*x,4+4*y,-10,2.1,2.35,6,.22,0,a,false);
            b.part(DARK,5*x,4+5*y,-14,2.65,1.7,7,0,0,a,false);
            b.part(BRASS,5*x,4+5*y,-15,2.85,2,1.5,0,0,a,false);
            b.part(LILAC,4.1*x,4+4.1*y,-16,1.5,.39,4,0,0,a,true);
            b.part(SILVER,4.58*x,4+4.58*y,-18.2,2.42,1.9,2.8,-.52,0,a,false);
        }
        r.part(PURPLE,0,0,0,4.2,4.2,4.2,.73,.77,.2,true);
        r.part(LILAC,0,0,0,4.4,4.4,4.4,.1,.25,.6,true);
        r.ring(INDIGO,0,0,3.73,.65,.85,false);
        r.ring(PURPLE,0,0,3.88,.41,.92,true);
    }

    private void hammer() {
        b.b(BLUE,0,4,0,2.55,26,2.5);
        for(int i=-6;i<=5;i++)b.b(i%3==0 ? COPPER:WRAP,0,i,0,3,.84,3);
        b.b(BRASS,0,-8,0,4,2,4);b.b(DARK,0,8,0,4,4,4);
        b.b(DARK,0,15,0,8,9,16);
        b.b(COPPER,0,15,0,8.5,9.5,7);
        for(int s:SIDES) {
            b.b(BLUE,0,15,s*8,9,10,3);
            b.b(SILVER,0,15,s*10,9.8,10.6,1.3);
            b.b(STEEL,0,15,s*10.8,8,8.5,.52);
            b.l(YELLOW,0,15,s*6.2,8.35,9.35,.51);
            b.hub(BLACK,s*4.35,15,0,3.6,.72);
            b.hub(BRASS,s*4.78,15,0,2.9,.45);
            b.l(FIRE,s*5.1,15,0,.3,3.4,3.4);
            for(int j=-1;j<=1;j++) b.b(BLACK,0,15+j*2.55,11.12*s,7,.55,.25);
        }
        for(int j=0;j<8;j++) {
            double a=j*Math.PI/4;
            r.tilt(CREAM,0,2.2*Math.cos(a),2.2*Math.sin(a),10.55,.7,.81,a);
        }
    }

    private void blade() {
        b.b(LEATHER,0,0,0,2.6,12,2.6);
        for(int i=-4;i<5;i+=2)b.b(COPPER,0,i,0,2.8,.64,2.8);
        b.b(STEEL,0,14,0,2.35,17,5);
        b.b(BLUE,0,13,0,2.7,16,2.8);
        b.b(EDGE,0,14,-2.72,1.38,17,.83);
        b.tilt(SILVER,0,23,.4,2,5,3.4,.44);
        b.tilt(EDGE,0,23,-1.69,1.2,5.7,.84,.44);
        for(int j=0;j<5;j++) b.tilt(BRASS,0,9+j*2.64,2.85,2,1.6,1.8,-.54);
        for(int s:SIDES) {
            b.l(FIRE,s*1.39,14,0,.23,13,.85);
            b.tilt(BRASS,0,6.58,s*3.8,3,2.2,5.7,-s*.35);
        }
        b.hub(BLACK,0,6,0,3.3,4.8);
        r.hub(BRASS,0,0,0,2.75,5.1);r.l(YELLOW,0,0,0,5.4,2.5,2.5);
        for(int j=0;j<3;j++) {
            int k=j%2;
            b.b(j==1?BRASS:STEEL,0,-6-j*1.7,0,k==0?1:2.4,2.5,k==0?2.4:1);
        }
    }

    private void glove() {
        b.b(DARK,0,0,1,7.7,7.5,10);
        b.b(BRASS,0,0,5,8.6,8.5,2);
        b.b(LEATHER,0,0,6.3,7.85,7.85,1);
        b.b(BLUE,0,4,1,6.6,1.65,6);
        for(int i=0;i<3;i++) b.l(FIRE,0,4.9,2.8-i*1.6,4,.25,.7);
        for(int s:SIDES) {
            b.b(COPPER,s*4.25,0,0,2,4.5,8);
            b.b(SILVER,s*4.25,0,-4,1.52,2.2,5);
            b.b(GOLD,s*4.25,0,2,2.46,5.1,1.3);
        }
        for(int j=0;j<4;j++) {
            r.b(STEEL,-3.6+j*2.4,.5,-6.6,2.18,7.1,5.6);
            r.b(BRASS,-3.6+j*2.4,2.8,-7,2.28,3.5,5.6);
            r.b(EDGE,-3.6+j*2.4,2.6,-9.93,2,2.25,.5);
        }
        r.b(DARK,-4,-1.6,-5,3.7,3.7,5);
    }

    private void gear(boolean core) {
        r.ring(core?COPPER:STEEL,0,0,5.15,2.4,core?6:2.6,false);
        for(int i=0;i<10;i++) {
            double a=2*Math.PI*i/10;
            r.part(core?BRASS:SILVER,-6.8*Math.sin(a),6.8*Math.cos(a),0,2.5,2.3,core?4.7:2.4,0,0,a,false);
        }
        for(int sign:SIDES) {
            r.ring(core?GOLD:COPPER,0,sign*(core?3:1.32),4.4,.74,.36,false);
            if(core) {
                b.ring(DARK,0,sign*3.1,3.55,.98,.92,false);
                b.l(ICE,0,0,sign*3.38,4.52,4.52,.87);
                b.l(WHITE,0,0,sign*3.9,2,2,.49);
            }
        }
        if(core)b.b(BLACK,0,0,0,7,7,6);
    }

    private void chip(int index) {
        int color=new int[]{ICE,FIRE,YELLOW,LILAC}[index];
        b.b(BLUE,0,0,0,11,10,2.8);
        for(int s:SIDES) {
            b.b(BLACK,0,0,s*1.5,9,8,.6);
            for(int i=-2;i<=2;i++) b.b(GOLD,i*2.15,s*5.35,0,1.15,2.9,1.45);
            b.l(color,0,0,s*1.9,5.8,5.8,.46);
            b.b(DARK,0,0,s*2.2,4.6,4.6,.24);
            for(int i=0;i<=index;i++) b.l(color,(i-index*.5)*1.13,0,s*2.42,.58,2.95,.24);
        }
    }

    private void crystal() {
        b.b(DARK,0,-5,0,11,3,11);b.b(BRASS,0,-3.4,0,10,1,10);
        for(int s:SIDES)for(int t:SIDES)b.b(STEEL,s*4,-2,t*4,2.1,5.5,2.1);
        for(int i=-4;i<=4;i++) {
            double width=6.9-1.24*Math.abs(i);
            r.part(i%2==0 ? ICE : TEAL,0,i*1.36,0,width,1.42,width,0,.785,0,true);
        }
    }
}
