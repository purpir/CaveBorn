package ru.purpir.city;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.*;
import net.minecraft.block.Blocks;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.AmethystClusterBlock;
import net.minecraft.state.property.Properties;
import net.minecraft.client.gui.Click;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.input.MouseInput;
import net.minecraft.entity.*;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.*;
import net.minecraft.registry.*;
import net.minecraft.registry.entry.RegistryEntryList;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import ru.purpir.client.screen.CityMapScreen;
import net.minecraft.util.math.*;
import net.minecraft.world.*;
import static ru.purpir.city.CityPlan.District.*;

public class CityTest implements FabricClientGameTest {
    ServerWorld w;
    ServerPlayerEntity p;
    CityPlan plan;
    void check(boolean ok,String name) {
        System.out.println("LAB "+(ok?"PASS ":"FAIL ")+name);
        if (!ok) throw new AssertionError(name);
    }
    void use(CityNode n,BlockPos at) {
        check(w.getBlockState(at).isOf(n.block),n+" "+at+" found "+w.getBlockState(at));
        CityEvents.use(p,at,n);
    }

    private static boolean geodeBlock(BlockState state) {
        return state.isOf(Blocks.AMETHYST_BLOCK) || state.isOf(Blocks.BUDDING_AMETHYST)
            || state.isOf(Blocks.CALCITE) || state.isOf(Blocks.SMOOTH_BASALT)
            || state.getBlock() instanceof AmethystClusterBlock;
    }

    private boolean hasGeodeOutsideCity() {
        // The fixed seed has no city around the world origin.
        for (int x=-6;x<=6;x++) for (int z=-6;z<=6;z++) {
            for (var section:w.getChunk(x,z).getSectionArray()) {
                if (section.hasAny(state->state.isOf(Blocks.BUDDING_AMETHYST))) return true;
            }
        }
        return false;
    }

    private BlockPos legacyFence() {
        return plan.center.add(plan.pitch/2,1,-4);
    }

    private void simulateOldBridge() {
        int flags=Block.NOTIFY_LISTENERS | Block.FORCE_STATE;
        w.setBlockState(legacyFence(),Blocks.DARK_OAK_FENCE.getDefaultState(),flags);
        w.setBlockState(legacyFence().east(2),Blocks.AIR.getDefaultState(),flags);
        check(!w.getBlockState(legacyFence()).get(Properties.WEST),"old isolated post reproduced");
    }

    private void checkOldBridge() {
        var state=w.getBlockState(legacyFence());
        check(state.get(Properties.WEST) && state.get(Properties.EAST),"old post reconnected");
        check(w.isAir(legacyFence().east(2)) && !w.getBlockState(legacyFence().east()).get(Properties.EAST),
            "player gap preserved");
    }

    private void checkCityTerrain() {
        int remnants=0,broken=0,borders=0;
        // Inspect the entire main cavern and the lower mine, including chunk boundaries.
        int r=plan.radius;
        BlockPos first=plan.center.add(-r,-14,-r), last=plan.center.add(r,25,r);
        for(int cx=first.getX()>>4;cx<=last.getX()>>4;cx++) {
            for(int cz=first.getZ()>>4;cz<=last.getZ()>>4;cz++) {
                var chunk=w.getChunk(cx,cz);
                for(int sy=first.getY()>>4;sy<=last.getY()>>4;sy++) {
                    var section=chunk.getSection(chunk.sectionCoordToIndex(sy));
                    if(!section.hasAny(CityTest::geodeBlock)) continue;
                    for(int x=0;x<16;x++) for(int z=0;z<16;z++) for(int y=0;y<16;y++) {
                        if(!geodeBlock(section.getBlockState(x,y,z))) continue;
                        int dx=Math.abs((cx<<4)+x-plan.center.getX());
                        int dz=Math.abs((cz<<4)+z-plan.center.getZ());
                        int dy=(sy<<4)+y-CityPlan.FLOOR;
                        if((Math.max(dx,dz)<=r && dy>=-2 && dy<=24)
                            || (Math.max(dx,dz)<=21 && dy>=-14 && dy<-2)) remnants++;
                    }
                }
            }
        }
        for(int s:new int[]{-1,1}) for(int n=-1;n<=1;n++) for(int edge:new int[]{-4,4}) {
            BlockPos mid=plan.center.add(s*(plan.pitch/2),1,n*plan.pitch+edge);
            for(int x=-5;x<=5;x++) {
                BlockPos pos=mid.add(x,0,0);
                BlockState state=w.getBlockState(pos);
                if(Math.abs(x)==5) {
                    if(!state.isOf(Blocks.DARK_OAK_LOG) || !w.getBlockState(pos.up(2)).isOf(Blocks.LANTERN)) broken++;
                } else {
                    if((pos.getX()&15)==0) borders++;
                    if(!state.isOf(Blocks.DARK_OAK_FENCE) || !state.get(Properties.EAST)
                        || !state.get(Properties.WEST)) broken++;
                }
            }
        }
        System.out.println("LAB TERRAIN geode blocks "+remnants+", damaged railing positions "+broken+", chunk seams "+borders);
        check(borders>0 && broken==0, "six bridges with connected rails and intact supports");
        check(remnants==0,"no geode fragments in city");
    }
    void hand(Item i,int c) {p.setStackInHand(net.minecraft.util.Hand.MAIN_HAND,new ItemStack(i,c));}

    void openMap(BlockPos at) {
        check(w.getBlockState(at).isOf(CityNode.MAP.block), "map panel " + at);
        go(at.south(2).withY(CityPlan.FLOOR + 1));
        hand(Items.AIR,0);
        var hit = new BlockHitResult(at.toCenterPos(), Direction.SOUTH, at, false);
        p.interactionManager.interactBlock(p,w,p.getMainHandStack(),Hand.MAIN_HAND,hit);
    }

    void checkMap(ClientGameTestContext c,boolean restored) {
        c.waitTicks(8);
        c.runOnClient(mc -> {
            check(mc.currentScreen instanceof CityMapScreen, "map opens on right click");
            var screen = mc.currentScreen;
            screen.mouseMoved(0,0);
            String title=screen.getNarratedTitle().getString();
            check(title.contains(restored ? "Вокзал" : "Площадь"), "current district " + title);
            check(title.contains(restored ? "Есть ток" : "Нет питания"), "map circuit");
        });
        c.waitTicks(2);
        System.out.println("LAB IMAGE "+c.takeScreenshot(restored?"station-map":"plaza-map"));
        c.runOnClient(mc -> {
            var screen=mc.currentScreen;
            double scale=Math.min((screen.width-8.)/500,(screen.height-8.)/310);
            double x=screen.width*.5+164*scale,y=screen.height*.5+77*scale;
            screen.mouseMoved(x,y);
            String line=screen.getNarratedTitle().getString();
            check(line.contains("Нижняя шахта") && line.contains("Y -51"),"hover mine " + line);
            check(line.contains(restored ? "Босс побеждён" : "Босс жив"),"map boss");
            screen.mouseClicked(new Click(x,y,new MouseInput(0,0)),false);
            screen.mouseMoved(0,0);
            check(screen.getNarratedTitle().getString().equals(line),"pin district");
            if(restored) {
                mc.getLanguageManager().setLanguage("en_us");
                mc.getLanguageManager().reload(mc.getResourceManager());
                check(screen.getNarratedTitle().getString().contains("Lower Mine"), "English map");
                mc.options.getGuiScale().setValue(3);
                mc.onResolutionChanged();
            }
            java.util.Set<String> visited = new java.util.HashSet<>();
            for(var d:CityPlan.District.values()) {
                var name=net.minecraft.text.Text.translatable(d.key()).getString();
                var note=net.minecraft.text.Text.translatable(d.key()+".note");
                check(mc.textRenderer.wrapLines(note,115).size()<=5,"note fits " + name);
                screen.keyPressed(new KeyInput(258,0,0));
                visited.add(screen.getNarratedTitle().getString());
            }
            check(visited.size()==10,"Tab visits all districts");
            for(var district:CityPlan.District.values()) {
                BlockPos at=plan.at(district).up();
                String coords="X "+at.getX()+"   Y "+at.getY()+"   Z "+at.getZ();
                check(visited.stream().anyMatch(s->s.contains(coords)),"map coordinates "+district);
            }
        });
        c.waitTicks(2);
        if(restored) System.out.println("LAB IMAGE "+c.takeScreenshot("mine-map-en"));
        c.runOnClient(mc -> {
            var screen=mc.currentScreen;
            if(restored) {
                mc.getLanguageManager().setLanguage("ru_ru");
                mc.getLanguageManager().reload(mc.getResourceManager());
                mc.options.getGuiScale().setValue(2);
                mc.onResolutionChanged();
                screen.keyPressed(new KeyInput(256,0,0));
            } else {
                double scale=Math.min((screen.width-8.)/500,(screen.height-8.)/310);
                screen.mouseClicked(new Click(screen.width*.5+226*scale, screen.height*.5-131*scale, new MouseInput(0,0)),false);
            }
            check(mc.currentScreen==null,"close map");
        });
    }
    void go(BlockPos site) {
        w.getChunk(site);
        p.requestTeleport(site.getX()+.5,site.getY(),site.getZ()+.5);
    }
    void exerciseBoss(CityMob boss,CityPlan.District district,BlockPos site) {
        p.changeGameMode(GameMode.SURVIVAL);
        p.addStatusEffect(new net.minecraft.entity.effect.StatusEffectInstance(net.minecraft.entity.effect.StatusEffects.RESISTANCE,900,5));
        boss.setTarget(p);
        if(district==LAB) boss.setHealth(200);
        float start=boss.getHealth();
        check(start==(district==LAB?200:boss.kind.hp),"initial hp "+district+" "+start);
        for(int i=1;i<=116;i++) {
            if(district==HALL && i==48) boss.setHealth(590);
            if(district==HALL && i==85) boss.setHealth(250);
            boss.mobTick(w);
            if(i==82 && district==MINE) check(boss.isInvisible(),"borer dive");
        }
        if(district==MINE) check(!boss.isInvisible() && boss.distanceTo(p)<2,"borer eruption");
        if(district==LAB) {
            check(boss.getHealth()>start,"healing generators");
            w.removeBlock(site.add(-5,1,-4),false);
            w.removeBlock(site.add(5,1,-4),false);
            float hp=boss.getHealth();
            for(int i=0;i<50;i++) boss.mobTick(w);
            check(boss.getHealth()==hp,"generators destroyed");
        }
        if(district==HALL) check(boss.getArmor()>=16 && p.getVelocity().length()>0,"king armor and pull");
        if(district!=MINE) {
            CitizenKind kind=district==WAREHOUSE?CitizenKind.RUST_AUTOMATON:district==HALL?CitizenKind.LOST_MINER:CitizenKind.GEAR_SPIDER;
            check(!w.getEntitiesByClass(CityMob.class,new Box(site).expand(9),m->m.kind==kind).isEmpty(),"boss adds "+kind);
        }
        p.changeGameMode(GameMode.CREATIVE);
    }
    private void equipment() {
        var base=plan.center.add(0,231,-10);
        go(base);
        p.changeGameMode(GameMode.SURVIVAL);
        p.setYaw(0);
        p.setPitch(0);
        p.setSneaking(false);
        for(int mode=0;mode<3;mode++) {
            hand(mode==2?CityGear.DRILL:CityGear.ROYAL_PICKAXE,1);
            if(mode==1) {
                p.setSneaking(true);
                CityGear.ROYAL_PICKAXE.use(w,p,net.minecraft.util.Hand.MAIN_HAND);
                p.setSneaking(false);
            }
            int r=mode==1?2:1,depth=mode==2?3:1;
            BlockPos face=base.add(0,1,1);
            for(BlockPos b:BlockPos.iterate(face.add(-r,-r,0),face.add(r,r,depth-1)))
                w.setBlockState(b,Blocks.STONE.getDefaultState());
            check(p.interactionManager.tryBreakBlock(face),"break start "+mode);
            int clear=0;
            for(BlockPos b:BlockPos.iterate(face.add(-r,-r,0),face.add(r,r,depth-1))) if(w.isAir(b)) clear++;
            check(clear==(r*2+1)*(r*2+1)*depth,"mining mode "+mode+" blocks "+clear);
        }
        check(CityGear.mineral(new ItemStack(Items.RAW_IRON)) && !CityGear.mineral(new ItemStack(Items.APPLE)), "ore pack filter");
        p.equipStack(EquipmentSlot.HEAD,new ItemStack(CityGear.CROWN));
        var automaton=CitizenKind.RUST_AUTOMATON.spawn(w,base.add(3,0,0));
        automaton.setTarget(p);
        automaton.interactMob(p,net.minecraft.util.Hand.MAIN_HAND);
        check(automaton.getTarget()==null,"crown calms guard");
        p.equipStack(EquipmentSlot.HEAD,new ItemStack(CityGear.HELMET));
        p.age=(p.age/4)*4;
        CityGear.tick(p);
        var beam=base.add(0,1,5);
        check(w.getBlockState(beam).getLuminance()==15,"helmet beam "+w.getBlockState(beam));
        p.equipStack(EquipmentSlot.HEAD,ItemStack.EMPTY);
        p.changeGameMode(GameMode.CREATIVE);
    }
    @Override public void runTest(ClientGameTestContext c) {
        c.runOnClient(mc->{
            mc.getLanguageManager().setLanguage("ru_ru");
            mc.getLanguageManager().reload(mc.getResourceManager());
            mc.options.getGuiScale().setValue(2);
            mc.options.getViewDistance().setValue(7);
            mc.onResolutionChanged();
        });
        net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave save;
        try (var game=c.worldBuilder().setUseConsistentSettings(false).adjustSettings(b->{
                b.setSeed("583217");b.setGenerateStructures(true);b.setDifficulty(Difficulty.NORMAL);b.setCheatsEnabled(true);
            }).create()) {
            save=game.getWorldSave();
            var server=game.getServer();
            server.runOnServer(s->{
                p=s.getPlayerManager().getPlayerList().getFirst();
                p.changeGameMode(GameMode.CREATIVE);
                w=p.getEntityWorld();
                var entry=w.getRegistryManager().getOrThrow(RegistryKeys.STRUCTURE).getOrThrow(RegistryKey.of(RegistryKeys.STRUCTURE,MinersCity.ID));
                var result=w.getChunkManager().getChunkGenerator().locateStructure(w,RegistryEntryList.of(entry),BlockPos.ORIGIN,96,false);
                check(result!=null,"locate city "+result);
                BlockPos middle=new ChunkPos(result.getFirst()).getCenterAtY(-40);
                w.getChunk(middle);
                plan=CityPlan.find(w,middle);
                check(plan!=null,"structure references "+middle);
                System.out.println("LAB PLAN "+plan.sites);
                check(hasGeodeOutsideCity(),"natural geode outside city");
                checkCityTerrain();
                simulateOldBridge();
                go(plan.center.add(0,1,-11));
            });
            c.waitTicks(120);
            server.runOnServer(s->checkOldBridge());
            System.out.println("LAB IMAGE "+c.takeScreenshot("plaza"));
            server.runOnServer(s -> openMap(plan.center.add(0,2,7)));
            checkMap(c,false);
            server.runOnServer(s->{
                for(var d:CityPlan.District.values()) {
                    if(d==MINE || d==PLAZA) continue;
                    var at=plan.at(d).add(-4,1,12);
                    w.getChunk(at);
                    check(w.getBlockEntity(at) instanceof Inventory inv && inv.getStack(0).isOf(Items.WRITTEN_BOOK),"stash "+d);
                }
                var at=plan.at(POWER);
                go(at.add(0,1,-1));
                hand(CityGear.FUSE,3);
                use(CityNode.GENERATOR,at.add(0,1,-3));
                for(int i=0;i<8;i++) use(CityNode.BREAKER,at.add(i*2-7,1,3));
                use(CityNode.LIFT,plan.center.add(6,1,0));
                check(p.getBlockY()==-27,"lift");
                go(plan.at(FOUNDRY).up());
                hand(Items.RAW_IRON,1);
                use(CityNode.CRUSHER,plan.at(FOUNDRY).add(-9,1,0));
            });
            c.waitTicks(100);
            server.runOnServer(s->{
                var output=(Inventory)w.getBlockEntity(plan.at(FOUNDRY).add(9,1,0));
                check(output.getStack(0).getCount()==2,"conveyor "+output.getStack(0));
                go(plan.center.add(0,1,plan.track-3));
                use(CityNode.TRAIN,plan.center.add(0,1,plan.track-2));
                check(p.hasVehicle(),"rail boarding");
            });
            c.waitTicks(25);
            server.runOnServer(s->{
                System.out.println("LAB TRAIN "+p.getBlockPos());
                check(p.getBlockX()>plan.center.getX()+3,"rail movement");
                p.stopRiding();
                use(CityNode.SWITCH,plan.center.add(7,1,plan.track-2));
                check(w.getBlockState(plan.center.add(-9,1,plan.track)).get(net.minecraft.block.RailBlock.SHAPE)==net.minecraft.block.enums.RailShape.NORTH_WEST,"junction");
                var hall=plan.at(HALL);
                for(var d:new CityPlan.District[]{WAREHOUSE,LAB,MINE,HALL}) {
                    var site=plan.at(d);
                    go(site.add(2,1,4));
                    if(d==HALL) {
                        Item[] seals={CityGear.WARDEN_SEAL,CityGear.ENGINEER_SEAL,CityGear.BORER_SEAL};
                        for(int i=0;i<3;i++) {
                            hand(seals[i],1);
                            use(CityNode.SOCKET,hall.add(i*2-2,1,9));
                        }
                        check(w.isAir(hall.add(0,2,6)),"gate clear");
                    }
                    use(d==HALL?CityNode.GATE:CityNode.SUMMON,site.add(0,1,8));
                    var mobs=w.getEntitiesByClass(CityMob.class,new Box(site).expand(20),m->m.kind==d.boss());
                    check(mobs.size()==1,"boss "+d);
                    exerciseBoss(mobs.getFirst(),d,site);
                    mobs.getFirst().kill(w);
                    if(d!=HALL) {
                        var seal=d==LAB?CityGear.ENGINEER_SEAL:d==MINE?CityGear.BORER_SEAL:CityGear.WARDEN_SEAL;
                        check(!w.getEntitiesByClass(ItemEntity.class,new Box(site).expand(9),e->e.getStack().isOf(seal)).isEmpty(),"seal drop "+d);
                    }
                }
                hand(Items.AIR,0);
                use(CityNode.TREASURE,hall.add(0,2,-7));
                check(p.getInventory().contains(new ItemStack(CityGear.CROWN)),"treasure");
                go(plan.center.add(-4,1,-5));
                hand(CityGear.ANCIENT_CRYSTAL,1);
                use(CityNode.RESTORE,plan.center.add(-6,1,0));
                check(w.getEntitiesByClass(CityMob.class,new Box(plan.center).expand(16),m->m.kind.friendly()).size()==4,"restore");
                openMap(plan.at(STATION).add(7,1,7));
            });
            checkMap(c,true);
            server.runOnServer(s->{
                p.changeGameMode(GameMode.SPECTATOR);
                go(plan.center.add(26,11,-29));
                p.addStatusEffect(new net.minecraft.entity.effect.StatusEffectInstance(net.minecraft.entity.effect.StatusEffects.NIGHT_VISION,1200,0,false,false));
            });
            c.waitTicks(60);
            c.runOnClient(mc->{mc.options.hudHidden=true;mc.player.setYaw(39);mc.player.setPitch(10);});
            c.waitTicks(40);
            System.out.println("LAB IMAGE "+c.takeScreenshot("restored"));
            server.runOnServer(s->{
                for(int a=-10;a<11;a++) for(int b=-10;b<0;b++) w.setBlockState(plan.center.add(a,230,b),Blocks.DEEPSLATE_TILES.getDefaultState());
                go(plan.center.add(0,233,-14));
                for (int i=0;i<4;i++) {
                    var mob=CitizenKind.values()[6+i].spawn(w,plan.center.add(i*4-6,231,-5));
                    mob.setAiDisabled(true);
                    mob.setYaw(180);
                    mob.setBodyYaw(180);
                    mob.setHeadYaw(180);
                }
            });
            c.waitTicks(14);
            c.runOnClient(mc->{mc.player.setYaw(0);mc.player.setPitch(7);});
            c.waitTicks(12);
            System.out.println("LAB IMAGE "+c.takeScreenshot("lineup"));
            server.runOnServer(s->equipment());
            c.waitTicks(25);
            server.runOnServer(s->{
                check(w.getBlockState(plan.center.add(0,232,-5)).getLuminance()==0,"helmet light expires");
                go(plan.center.add(0,1,-11));
            });
        }
        try(var reopened=save.open()) {
            reopened.getServer().runOnServer(s->{
                p=s.getPlayerManager().getPlayerList().getFirst();
                w=p.getEntityWorld();
                w.getChunk(plan.center);
                check(CityPlan.find(w,plan.center)!=null,"structure after reload");
                p.changeGameMode(GameMode.SURVIVAL);
                hand(CityGear.ANCIENT_CRYSTAL,1);
                use(CityNode.RESTORE,plan.center.add(-6,1,0));
                check(p.getMainHandStack().isOf(CityGear.ANCIENT_CRYSTAL),"restore flag survives reload");
                use(CityNode.LIFT,plan.center.add(6,1,0));
                check(p.getBlockY()==-27,"power after reload");
                checkOldBridge();
                p.changeGameMode(GameMode.SPECTATOR);
                go(plan.center.add(plan.pitch/2,1,-2));
                p.addStatusEffect(new net.minecraft.entity.effect.StatusEffectInstance(net.minecraft.entity.effect.StatusEffects.NIGHT_VISION,1200,0,false,false));
            });
            c.waitTicks(45);
            c.runOnClient(mc->{mc.options.hudHidden=true;mc.player.setYaw(0);mc.player.setPitch(10);});
            c.waitTicks(10);
            System.out.println("LAB IMAGE "+c.takeScreenshot("bridge"));
            System.out.println("LAB DONE");
        }
    }
}
