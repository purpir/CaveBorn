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
import net.minecraft.inventory.SimpleInventory;
import net.minecraft.item.*;
import net.minecraft.registry.*;
import net.minecraft.registry.entry.RegistryEntryList;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.screen.SimpleNamedScreenHandlerFactory;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import ru.purpir.client.screen.CityMapScreen;
import net.minecraft.util.math.*;
import net.minecraft.world.*;
import net.minecraft.world.gen.feature.DefaultFeatureConfig;
import net.minecraft.world.gen.feature.util.FeatureContext;
import ru.purpir.world.ModFeatures;
import ru.purpir.item.ModItems;
import static ru.purpir.city.CityPlan.District.*;

public class CityTest implements FabricClientGameTest {
    ServerWorld w;
    ServerPlayerEntity p;
    CityPlan plan;
    java.util.UUID pillarOccupantId;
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

    private void checkMineAndBars() {
        int broken=0;
        for(var district:new CityPlan.District[]{POWER,LAB,FOUNDRY,WAREHOUSE,BARRACKS,HALL}) {
            boolean hall=district==HALL;
            int width=hall?6:2;
            for(int i=-width;i<=width;i++) for(int y=1;y<=(hall?6:5);y++) {
                var pos=plan.at(district).add(hall?i:12,y,hall?6:i);
                var state=w.getBlockState(pos);
                if(!state.isOf(Blocks.IRON_BARS) || !state.get(hall?Properties.WEST:Properties.NORTH)
                    || !state.get(hall?Properties.EAST:Properties.SOUTH)) broken++;
            }
        }
        check(broken==0,"connected hall and five district grilles, broken "+broken);
        for(int side:new int[]{-1,1}) for(int x=7;x<=9;x++) for(int y=1;y<=6;y++) {
            var state=w.getBlockState(plan.at(HALL).add(side*x,y,6));
            if(!state.isOf(y==6?Blocks.WAXED_EXPOSED_CUT_COPPER:Blocks.POLISHED_BASALT))
                throw new AssertionError("gate inside pillar "+state);
        }
        for(int x=19;x<=20;x++) for(int z=-20;z<=-15;z++) {
            BlockPos bed=plan.center.add(x,-2,z);
            if(!w.getBlockState(bed).isSolidBlock(w,bed) || !w.getBlockState(bed.up()).isOf(Blocks.WATER)) broken++;
        }
        check(broken==0,"lake above mine has continuous bed");
        for(int x=-2;x<=2;x++) for(int y=-11;y<=-9;y++) {
            BlockPos pos=plan.center.add(x,y,21);
            var expected=x==0 && y<-9?Blocks.WAXED_OXIDIZED_COPPER_DOOR:Blocks.GLASS;
            Block support=Math.abs(x)==2?Blocks.AIR:Blocks.DEEPSLATE_BRICKS;
            if(x==0 && y==-10) support=CityBuilder.pillarOre(plan.center.getX(),plan.center.getZ()+18);
            if(!w.isAir(pos.north()) || !w.getBlockState(pos.north(2)).isOf(support) || !w.getBlockState(pos).isOf(expected)
                || !w.getBlockState(pos.south()).isOf(Blocks.WATER))
                throw new AssertionError("Unexpected tunnel section at "+pos+": "+w.getBlockState(pos.north(2))
                    +" "+w.getBlockState(pos.north())+" "+w.getBlockState(pos)+" "+w.getBlockState(pos.south()));
        }
        BlockPos door=plan.center.add(0,-11,21);
        check(w.getBlockState(door).get(Properties.DOUBLE_BLOCK_HALF)==net.minecraft.block.enums.DoubleBlockHalf.LOWER
            && w.getBlockState(door.up()).get(Properties.DOUBLE_BLOCK_HALF)==net.minecraft.block.enums.DoubleBlockHalf.UPPER,
            "intact 3x3 pillar face, dry walkway, recessed window and flooded passage");
    }

    private void simulateOldMineAndBars() {
        int flags=Block.NOTIFY_LISTENERS | Block.FORCE_STATE;
        for(int x=-2;x<=2;x++) for(int y=-11;y<=-9;y++) {
            BlockPos old=plan.center.add(x,y,19);
            w.setBlockState(old,(x==0 && y<-9?Blocks.WATER:Blocks.GLASS).getDefaultState(),flags);
            for(int z=1;z<=2;z++) w.setBlockState(old.south(z),Blocks.WATER.getDefaultState(),flags);
        }
        // Keep the recess occupied through the first migration, then exercise a city
        // whose window has already moved but whose support is still missing.
        var pillarOccupant=EntityType.MANNEQUIN.create(w,SpawnReason.COMMAND);
        pillarOccupant.setPosition(plan.center.add(0,-11,19).toBottomCenterPos());
        pillarOccupantId=pillarOccupant.getUuid();
        check(w.spawnEntity(pillarOccupant),"occupy old window");
        w.setBlockState(plan.center.add(20,-2,-16),Blocks.AIR.getDefaultState(),flags);
        w.setBlockState(plan.at(HALL).add(0,2,6),Blocks.IRON_BARS.getDefaultState(),flags);
        w.setBlockState(plan.at(HALL).add(8,3,6),Blocks.IRON_BARS.getDefaultState(),flags);
        w.setBlockState(plan.at(HALL).add(-3,10,6),Blocks.DARK_OAK_LOG.getDefaultState(),flags);
        w.setBlockState(plan.at(LAB).add(12,2,0),Blocks.IRON_BARS.getDefaultState(),flags);
    }

    private void simulateOldBridge() {
        int flags=Block.NOTIFY_LISTENERS | Block.FORCE_STATE;
        w.setBlockState(legacyFence(),Blocks.DARK_OAK_FENCE.getDefaultState(),flags);
        w.setBlockState(legacyFence().east(2),Blocks.AIR.getDefaultState(),flags);
        check(!w.getBlockState(legacyFence()).get(Properties.WEST),"old isolated post reproduced");
        BlockPos old=plan.center.add(-plan.pitch/2,0,3);
        w.getChunk(old).removeAttached(CityEvents.LIGHTS);
        w.getChunk(old.add(5,3,1)).removeAttached(CityEvents.LIGHTS);
        w.setBlockState(old,Blocks.DARK_OAK_PLANKS.getDefaultState(),flags);
        w.setBlockState(old.west(3),Blocks.WAXED_EXPOSED_CUT_COPPER.getDefaultState(),flags);
        w.setBlockState(old.east(3),Blocks.DIAMOND_BLOCK.getDefaultState(),flags);
        w.setBlockState(old.add(5,3,1),Blocks.LANTERN.getDefaultState(),flags);
    }

    private void checkOldBridge() {
        var state=w.getBlockState(legacyFence());
        check(state.get(Properties.WEST) && state.get(Properties.EAST),"old post reconnected");
        check(w.isAir(legacyFence().east(2)) && !w.getBlockState(legacyFence().east()).get(Properties.EAST),
            "player gap preserved");
        BlockPos old=plan.center.add(-plan.pitch/2,0,3);
        check(w.getBlockState(old).isOf(Blocks.WAXED_COPPER_BULB)
            && w.getBlockState(old.add(5,3,1)).isOf(Blocks.WAXED_COPPER_BULB),"legacy bridge retrofitted");
        check(w.getBlockState(old.east(3)).isOf(Blocks.DIAMOND_BLOCK),"custom deck preserved");
    }

    private void bulb(BlockPos pos,boolean on,String name) {
        var state=w.getBlockState(pos);
        check(state.isOf(Blocks.WAXED_COPPER_BULB) && state.get(Properties.LIT)==on
            && state.getLuminance()==(on?15:0),name+" "+pos+" "+state);
    }

    private void checkPlazaLights(boolean on) {
        int mid=plan.pitch/2;
        bulb(plan.center.add(mid+5,3,-4),on,"bridge post");
        bulb(plan.center.add(mid,0,-3),on,"deck");
        bulb(plan.center.add(mid,-4,8),on,"canal bed");
        bulb(plan.center.add(mid,-6,-24),on,"deep lake");
        bulb(plan.center.add(mid+5,-2,8),on,"quay underwater");
        bulb(plan.center.add(mid+5,2,8),on,"quay post");
        bulb(plan.center.add(2,1,2),on,"fountain");
        bulb(plan.center.add(6,12,16),on,"gallery");
        bulb(plan.center.add(0,-12,24),on,"flooded tunnel");
        bulb(plan.at(MINE).add(18,5,1),on,"mine column");
    }

    private void viewCanal() {
        p.changeGameMode(GameMode.SPECTATOR);
        go(plan.center.add(plan.pitch/2,7,-14));
    }

    private void measureLight(boolean on) {
        BlockPos water=plan.center.add(plan.pitch/2,-3,8);
        int wet=w.getLightLevel(LightType.BLOCK,water);
        int deck=w.getLightLevel(LightType.BLOCK,plan.center.add(plan.pitch/2,1,-3));
        check(w.getBlockState(water).isOf(Blocks.WATER) && (on ? wet>=13 && deck>=13 : wet<8 && deck<8),
            "actual light on="+on+" underwater="+wet+" bridge="+deck);
        int samples=0,lit=0,lamps=0;
        int r=plan.radius-5;
        for(int x=-r;x<=r;x++) for(int z=-r;z<=r;z++) {
            BlockPos foot=plan.center.add(x,1,z);
            var chunk=w.getChunkManager().getWorldChunk(foot.getX()>>4,foot.getZ()>>4);
            if(chunk==null) continue;
            if(chunk.getBlockState(foot).isAir() && chunk.getBlockState(foot.down()).isSolidBlock(w,foot.down())) {
                samples++;
                if(w.getLightLevel(LightType.BLOCK,foot)>0) lit++;
            }
            for(int y=-12;y<=20;y++) {
                var block=chunk.getBlockState(foot.add(0,y-1,0));
                if(block.isOf(Blocks.WAXED_COPPER_BULB) && block.get(Properties.LIT)) lamps++;
            }
        }
        check(samples>10000 && (on ? lit>samples*.9 && lamps>500 : lamps==0),
            "city lighting on="+on+" lit samples="+lit+"/"+samples+" bulbs="+lamps);
    }

    private void picture(ClientGameTestContext c,boolean on) {
        c.waitTicks(45);
        c.runOnClient(mc->{mc.options.hudHidden=true;mc.player.setYaw(0);mc.player.setPitch(25);});
        c.waitTicks(12);
        System.out.println("LAB IMAGE "+c.takeScreenshot(on?"lights-on":"lights-off"));
        c.runOnClient(mc->mc.options.hudHidden=false);
    }

    private boolean tryCamp(BlockPos pos,int seed) {
        return ModFeatures.MINERS_CAMP.generate(new FeatureContext<>(java.util.Optional.empty(), w,
            w.getChunkManager().getChunkGenerator(),net.minecraft.util.math.random.Random.create(seed),
            pos,DefaultFeatureConfig.INSTANCE));
    }

    private void checkCamps() {
        BlockPos mine=plan.at(MINE);
        for(int i=0;i<8;i++) check(!tryCamp(mine,i),"camp rejected in lower mine seed "+i);
        BlockPos edge=mine.east(plan.radius);
        check(MinersCity.intersectsGeneration(w,BlockBox.create(edge.north(3),edge.add(5,9,3))),
            "camp with one column inside the city rejected");
        check(!MinersCity.intersectsGeneration(w,BlockBox.create(edge.add(1,0,-3),edge.add(6,9,3))),
            "outside camp allowed in same border chunk");
        // Give the feature a flat, dry cave floor at the same depth outside the structure.
        BlockPos cave=edge.east(20);
        for(BlockPos b:BlockPos.iterate(cave.add(-9,0,-9),cave.add(9,4,9))) {
            w.setBlockState(b,(b.getY()==cave.getY()?Blocks.DEEPSLATE:Blocks.AIR).getDefaultState(),
                Block.NOTIFY_LISTENERS);
        }
        check(tryCamp(cave,0),"camp generates in a cave outside city");
    }

    private int roofHoles(BlockPos at) {
        int holes=0;
        for(BlockPos b:BlockPos.iterate(at.add(-5,5,-5),at.add(5,5,5))) {
            if(!w.isAir(b)) continue;
            holes++;
            for(int y=1;y<=3;y++) if(!w.isAir(b.up(y)))
                throw new AssertionError("unsupported roof over opening at "+b.up(y));
        }
        return holes;
    }

    private void checkRuins() {
        // The fixed seed gives both roadside variants and a collapsed house across a chunk seam.
        BlockPos ruined=plan.at(HOUSING).add(-7,0,-6);
        int intact=roofHoles(plan.at(HOUSING).add(7,0,-6));
        int small=roofHoles(plan.center.add(10,0,-plan.pitch/2));
        int medium=roofHoles(plan.center.add(-plan.pitch-10,0,-plan.pitch/2));
        int large=roofHoles(ruined);
        check(intact==0 && small>0 && medium>small && large>medium,
            "different roof breaks "+intact+" "+small+" "+medium+" "+large);
        check(w.getBlockState(ruined.add(-2,2,-3)).isOf(Blocks.STRIPPED_SPRUCE_LOG)
                && w.getBlockState(ruined.add(-2,2,-3)).get(Properties.AXIS)==Direction.Axis.X,
            "fallen timber lies across the broken wall");
        check(w.getBlockState(ruined.add(-3,2,-4)).isOf(Blocks.WAXED_OXIDIZED_CUT_COPPER_SLAB),
            "debris matches the weathered copper roof");
        check(w.getBlockState(ruined.add(-5,5,-4)).isOf(Blocks.DARK_OAK_LOG),"lamp post through ruined eaves");
        check(w.isAir(ruined.add(0,1,4)) && w.isAir(ruined.add(0,2,4))
            && w.getBlockState(plan.at(HOUSING).add(-9,0,1)).isOf(Blocks.LADDER),"door and cellar accessible");
    }

    private void ruinPhoto(ClientGameTestContext c,float yaw,float pitch,String title) {
        c.waitTicks(22);
        c.runOnClient(mc->{mc.options.hudHidden=true;mc.player.setYaw(yaw);mc.player.setPitch(pitch);});
        c.waitTicks(12);
        System.out.println("LAB IMAGE "+c.takeScreenshot(title));
        c.runOnClient(mc->mc.options.hudHidden=false);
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
            for(int k=-3;k<=3;k+=3)
                if(!w.getBlockState(mid.add(k,-1,-Integer.signum(edge))).isOf(Blocks.WAXED_COPPER_BULB)) broken++;
            for(int x=-5;x<=5;x++) {
                BlockPos pos=mid.add(x,0,0);
                BlockState state=w.getBlockState(pos);
                if(Math.abs(x)==5) {
                    if(!state.isOf(Blocks.DARK_OAK_LOG) || !w.getBlockState(pos.up(2)).isOf(Blocks.WAXED_COPPER_BULB)) broken++;
                } else {
                    if((pos.getX()&15)==0) borders++;
                    if(!state.isOf(Blocks.DARK_OAK_FENCE) || !state.get(Properties.EAST)
                        || !state.get(Properties.WEST)) broken++;
                }
            }
        }
        System.out.println("LAB TERRAIN geode blocks "+remnants+", damaged railing positions "+broken+", chunk seams "+borders);
        check(borders>0 && broken==0, "six bridges with connected rails, intact supports and 36 deck lights");
        check(remnants==0,"no geode fragments in city");
    }
    void hand(Item i,int c) {p.setStackInHand(net.minecraft.util.Hand.MAIN_HAND,new ItemStack(i,c));}

    private CityMob spawnFromEgg(CitizenKind kind,BlockPos floor) {
        hand(kind.spawnEgg,1);
        var egg=p.getMainHandStack();
        check(SpawnEggItem.forEntity(kind.type)==kind.spawnEgg && kind.spawnEgg.getEntityType(egg)==kind.type,
            "egg binding "+kind);
        var hit=new BlockHitResult(floor.toCenterPos().add(0,.5,0),Direction.UP,floor,false);
        var result=egg.useOnBlock(new ItemUsageContext(p,Hand.MAIN_HAND,hit));
        var mobs=w.getEntitiesByClass(CityMob.class,new Box(floor.up()).expand(1),
            m->m.kind==kind && !m.citySpawn && m.isAlive());
        check(result.isAccepted() && mobs.size()==1,"egg spawns "+kind);
        var mob=mobs.getFirst();
        check(mob.getPickBlockStack().isOf(kind.spawnEgg),"pick block "+kind);
        return mob;
    }

    private void checkEggs() {
        var floor=plan.center.add(0,0,-10);
        go(floor.add(0,1,-3));
        var display=new SimpleInventory(27);
        for(var kind:CitizenKind.values()) {
            var mob=spawnFromEgg(kind,floor);
            mob.discard();
            int i=kind.ordinal();
            display.setStack(i<6?i+1:i<10?i+5:i+10,new ItemStack(kind.spawnEgg));
        }
        var warehouse=plan.at(WAREHOUSE);
        go(warehouse.add(0,1,3));
        var boss=spawnFromEgg(CitizenKind.WAREHOUSE_WARDEN,warehouse);
        boss.mobTick(w);
        boss.kill(w);
        check(w.getEntitiesByClass(ItemEntity.class,new Box(warehouse).expand(8),
            e->e.getStack().isOf(CityGear.WARDEN_SEAL) || e.getStack().isOf(CityGear.VAULT_KEY)).isEmpty(),
            "egg boss gives no city progress items");
        boss.discard();
        hand(Items.AIR,0);
        go(plan.center.add(0,1,-11));
        p.openHandledScreen(new SimpleNamedScreenHandlerFactory(
            (sync,inv,user)->GenericContainerScreenHandler.createGeneric9x3(sync,inv,display),
            Text.translatable("city.caveborn.title")));
    }

    private void checkEggTabs(ClientGameTestContext c) {
        c.waitTicks(10);
        c.runOnClient(mc->{
            ItemGroups.updateDisplayContext(mc.world.getEnabledFeatures(),true,mc.world.getRegistryManager());
            for(var key:java.util.List.of(ModItems.CAVEBORN_GROUP,ItemGroups.SPAWN_EGGS)) {
                var stacks=Registries.ITEM_GROUP.get(key).getDisplayStacks();
                for(var kind:CitizenKind.values())
                    check(stacks.stream().filter(stack->stack.isOf(kind.spawnEgg)).count()==1,
                        "one "+kind+" egg in "+key.getValue());
            }
            for(var kind:CitizenKind.values())
                check(kind.spawnEgg.getName().getString().startsWith("Яйцо призыва "),"Russian egg "+kind);
            mc.options.getGuiScale().setValue(4);
            mc.onResolutionChanged();
        });
        c.waitTicks(6);
        System.out.println("LAB IMAGE "+c.takeScreenshot("spawn-eggs"));
        c.runOnClient(mc->{
            mc.player.closeHandledScreen();
            mc.options.getGuiScale().setValue(2);
            mc.onResolutionChanged();
        });
        c.waitTicks(4);
    }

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
                for(var kind:CitizenKind.values())
                    check(kind.spawnEgg.getName().getString().equals(kind.type.getName().getString()+" Spawn Egg"),
                        "English egg "+kind);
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
            mc.options.getViewDistance().setValue(10);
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
                checkRuins();
                checkCamps();
                checkMineAndBars();
                simulateOldMineAndBars();
                simulateOldBridge();
                go(plan.center.add(0,1,-11));
            });
            c.waitTicks(120);
            server.runOnServer(s->{
                check(w.isAir(plan.center.add(0,-11,19))
                    && w.getBlockState(plan.center.add(0,-11,21)).isOf(Blocks.WAXED_OXIDIZED_COPPER_DOOR),
                    "moved window, occupied pillar repair deferred");
                // The mine chunk can reload while the player travels to the city.
                w.getEntity(pillarOccupantId).discard();
            });
            c.waitTicks(40);
            server.runOnServer(s->{
                check(w.getEntity(pillarOccupantId)==null,"old window vacated");
                checkOldBridge();
                checkMineAndBars();
                BlockPos door=plan.center.add(0,-11,21);
                ((net.minecraft.block.DoorBlock)Blocks.WAXED_OXIDIZED_COPPER_DOOR).setOpen(p,w,w.getBlockState(door),door,true);
                check(w.getBlockState(door.up()).get(Properties.OPEN),"tunnel door opens");
            });
            c.waitTicks(25);
            server.runOnServer(s->{
                BlockPos door=plan.center.add(0,-11,21);
                check(w.isAir(door.north()) && w.isAir(door.north().up()),"open door retains water");
                ((net.minecraft.block.DoorBlock)Blocks.WAXED_OXIDIZED_COPPER_DOOR).setOpen(p,w,w.getBlockState(door),door,false);
            });
            System.out.println("LAB IMAGE "+c.takeScreenshot("plaza"));
            server.runOnServer(s->checkEggs());
            checkEggTabs(c);
            server.runOnServer(s -> openMap(plan.center.add(0,2,7)));
            checkMap(c,false);
            server.runOnServer(s->viewCanal());
            picture(c,false);
            server.runOnServer(s->{
                measureLight(false);
                checkPlazaLights(false);
                p.changeGameMode(GameMode.CREATIVE);
                for(var d:CityPlan.District.values()) {
                    if(d==MINE || d==PLAZA) continue;
                    var at=plan.at(d).add(-4,1,12);
                    w.getChunk(at);
                    check(w.getBlockEntity(at) instanceof Inventory inv && inv.getStack(0).isOf(Items.WRITTEN_BOOK),"stash "+d);
                }
                var at=plan.at(POWER);
                go(at.add(0,1,-1));
                use(CityNode.DOOR,at.add(11,1,1));
                check(w.getBlockState(at.add(12,1,0)).isOf(Blocks.IRON_BARS),"unpowered gate stays shut");
                hand(CityGear.FUSE,3);
                use(CityNode.GENERATOR,at.add(0,1,-3));
                bulb(at.add(7,7,6),true,"plant lights after repair");
                for(int i=0;i<8;i++) bulb(at.add(i*2-7,0,3),false,"breaker indicator "+i);
                var removed=plan.center.add(-plan.pitch/2-3,0,3);
                bulb(removed,false,"lamp before player edit");
                w.setBlockState(removed,Blocks.DARK_OAK_PLANKS.getDefaultState());
                BlockPos platform=plan.center.add(0,0,plan.track-3);
                bulb(platform,false,"station initially dark");
                use(CityNode.BREAKER,at.add(-7,1,3));
                bulb(platform,true,"station switch");
                bulb(plan.center.add(plan.pitch/2,0,-3),false,"station independent of plaza");
                for(int i=1;i<8;i++) use(CityNode.BREAKER,at.add(i*2-7,1,3));
                for(int i=-1;i<=1;i++) bulb(plan.at(HALL).add(i*2,0,9),false,"empty socket "+i);
                check(w.getBlockState(removed).isOf(Blocks.DARK_OAK_PLANKS),"switch preserves replacement plank");
                checkPlazaLights(true);
                use(CityNode.BREAKER,at.add(-5,1,3));
                checkPlazaLights(false);
                bulb(platform,true,"station stays lit");
                use(CityNode.BREAKER,at.add(-5,1,3));
                viewCanal();
            });
            picture(c,true);
            server.runOnServer(s->{
                measureLight(true);
                checkPlazaLights(true);
                for(var d:CityPlan.District.values()) bulb(plan.at(d).add(5,4,10),true,"powered "+d);
                p.changeGameMode(GameMode.CREATIVE);
                go(plan.at(POWER).add(6,1,0));
            });
            BlockPos motor=plan.at(POWER).add(11,1,1), gate=motor.add(1,0,-1);
            c.waitTicks(35);
            c.runOnClient(mc->{mc.options.hudHidden=true;mc.player.setYaw(-90);mc.player.setPitch(-8);});
            c.waitTicks(6);
            System.out.println("LAB IMAGE "+c.takeScreenshot("gate-shut"));
            server.runOnServer(s->{
                checkMineAndBars();
                use(CityNode.DOOR,motor);
            });
            c.waitTicks(14);
            server.runOnServer(s->{
                int step=w.getBlockState(motor).get(CityGate.STEP);
                check(step>0 && step<CityGate.TRAVEL,"gate in motion "+step);
                var edge=gate.up(step/CityGate.SPEED);
                var shape=w.getBlockState(edge).getCollisionShape(w,edge);
                check(shape.getMin(Direction.Axis.Y)==(step%CityGate.SPEED)/(double)CityGate.SPEED,
                    "collision follows lower edge");
            });
            System.out.println("LAB IMAGE "+c.takeScreenshot("gate-rising"));
            c.waitTicks(38);
            System.out.println("LAB IMAGE "+c.takeScreenshot("gate-open"));
            server.runOnServer(s->go(plan.at(POWER).add(10,1,-2)));
            c.waitTicks(6);
            c.runOnClient(mc->{mc.player.setYaw(-45);mc.player.setPitch(-28);});
            server.runOnServer(s->{
                for(var cell:BlockPos.iterate(gate.north(2),gate.south(2).up(4)))
                    if(!w.isAir(cell)) throw new AssertionError("gate not clear at "+cell);
                w.setBlockState(gate,Blocks.DARK_OAK_PLANKS.getDefaultState());
                use(CityNode.DOOR,motor);
                check(w.getBlockState(gate).isOf(Blocks.DARK_OAK_PLANKS),"preserve player block in opening");
                w.removeBlock(gate,false);
                use(CityNode.DOOR,motor);
            });
            c.waitTicks(15);
            System.out.println("LAB IMAGE "+c.takeScreenshot("gate-lowering"));
            server.runOnServer(s->go(gate));
            c.waitTicks(55);
            server.runOnServer(s->{
                check(w.isAir(gate.up(4)) && w.getBlockState(motor).get(CityGate.STEP)==CityGate.TRAVEL,
                    "gate reverses above player");
                go(plan.at(POWER).add(6,1,0));
                use(CityNode.DOOR,motor);
            });
            c.waitTicks(70);
            c.runOnClient(mc->mc.options.hudHidden=false);
            server.runOnServer(s->{
                checkMineAndBars();
                // Isolate one bottom piece. Leave its neighbour attached only through the side.
                w.removeBlock(gate.up(),false);
                w.removeBlock(gate.north(),false);
                w.removeBlock(gate.south(),false);
                w.removeBlock(gate.north(2).up(),false);
                w.removeBlock(gate.north(2),false);
                w.removeBlock(gate.south(2).up(2),false);
                var connected=CityGate.attached(w,motor,CityGate.Layout.EAST);
                check((connected[2]&1)==0 && (connected[4]&1)!=0,"only top-connected bars move");
                use(CityNode.DOOR,motor);
            });
            c.waitTicks(50);
            server.runOnServer(s->{
                check(w.getBlockState(gate).isOf(Blocks.IRON_BARS) && w.isAir(gate.south(2))
                    && w.isAir(gate.up(4)),"loose piece stays and connected piece rises");
                use(CityNode.DOOR,motor);
            });
            c.waitTicks(50);
            server.runOnServer(s->{
                check(w.getBlockState(gate).isOf(Blocks.IRON_BARS) && w.getBlockState(gate.south(2)).isOf(Blocks.IRON_BARS)
                    && w.isAir(gate.up()) && w.isAir(gate.south(2).up(2)) && w.isAir(gate.north()),
                    "closing respects holes and loose bars");
                use(CityNode.DOOR,motor);
                p.changeGameMode(GameMode.SPECTATOR);
                go(plan.at(HOUSING).add(-11,7,-19));
            });
            ruinPhoto(c,-15,21,"ruin");
            server.runOnServer(s->go(plan.at(HOUSING).add(-10,12,-13)));
            ruinPhoto(c,-15,53,"ruin-roof");
            server.runOnServer(s->go(plan.center.add(-plan.pitch-16,6,-plan.pitch/2-11)));
            ruinPhoto(c,-26,20,"ruin-street");
            server.runOnServer(s->{
                p.changeGameMode(GameMode.CREATIVE);
                go(plan.center.add(5,1,0));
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
                for(var d:new CityPlan.District[]{WAREHOUSE,LAB,MINE}) {
                    var site=plan.at(d);
                    go(site.add(2,1,4));
                    CityMob extra=d==WAREHOUSE?spawnFromEgg(d.boss(),site):null;
                    use(CityNode.SUMMON,site.add(0,1,8));
                    if(extra!=null) extra.discard();
                    var mobs=w.getEntitiesByClass(CityMob.class,new Box(site).expand(20),m->m.kind==d.boss());
                    check(mobs.size()==1,"boss "+d);
                    exerciseBoss(mobs.getFirst(),d,site);
                    mobs.getFirst().kill(w);
                    var seal=d==LAB?CityGear.ENGINEER_SEAL:d==MINE?CityGear.BORER_SEAL:CityGear.WARDEN_SEAL;
                    check(!w.getEntitiesByClass(ItemEntity.class,new Box(site).expand(9),e->e.getStack().isOf(seal)).isEmpty(),"seal drop "+d);
                }
                go(plan.at(HALL).add(0,1,-3));
            });
            var hall=plan.at(HALL);
            var console=hall.add(0,1,8);
            c.waitTicks(24);
            c.runOnClient(mc->{mc.options.hudHidden=true;mc.player.setYaw(0);mc.player.setPitch(-21);});
            server.runOnServer(s->{
                Item[] seals={CityGear.WARDEN_SEAL,CityGear.ENGINEER_SEAL,CityGear.BORER_SEAL};
                for(int i=0;i<3;i++) {
                    hand(seals[i],1);
                    use(CityNode.SOCKET,hall.add(i*2-2,1,9));
                    if(i<2) check(w.getBlockState(hall.add(0,1,6)).isOf(Blocks.IRON_BARS),"hall locked after seal "+(i+1));
                }
                check(CityGate.moving(w.getBlockState(console)),"third seal starts lift");
            });
            c.waitTicks(17);
            System.out.println("LAB IMAGE "+c.takeScreenshot("hall-rising"));
            server.runOnServer(s->{
                int step=w.getBlockState(console).get(CityGate.STEP);
                check(step>0 && step<CityGate.Layout.HALL.travel,"hall in motion "+step);
                check(!w.getBlockState(hall.add(-6,5,6)).isOf(Blocks.IRON_BARS)
                    && !w.getBlockState(hall.add(6,5,6)).isOf(Blocks.IRON_BARS),"hall moves from pillar to pillar");
                var edge=hall.add(0,1+step/CityGate.SPEED,6);
                var shape=w.getBlockState(edge).getCollisionShape(w,edge);
                check(shape.getMin(Direction.Axis.Z)==7/16. && shape.getMax(Direction.Axis.X)==1
                    && shape.getMin(Direction.Axis.Y)==(step%CityGate.SPEED)/(double)CityGate.SPEED,"hall collision");
                use(CityNode.GATE,console);
                check(w.getBlockState(console).get(CityGate.STEP)==step,"king summon preserves lift progress");
                var kings=w.getEntitiesByClass(CityMob.class,new Box(hall).expand(20),m->m.kind==HALL.boss());
                check(kings.size()==1,"boss HALL");
                // Keep the summoned king out of the camera while the grille reaches the ceiling.
                kings.getFirst().refreshPositionAndAngles(hall.getX()+5.5,hall.getY()+1,hall.getZ()-4.5,0,0);
            });
            c.waitTicks(40);
            System.out.println("LAB IMAGE "+c.takeScreenshot("hall-raised"));
            c.runOnClient(mc->mc.options.hudHidden=false);
            server.runOnServer(s->{
                int raised=0;
                for(var cell:BlockPos.iterate(hall.add(-6,1,6),hall.add(6,6,6))) {
                    if(!w.isAir(cell) || !w.getBlockState(cell.up(6)).isOf(Blocks.IRON_BARS))
                        throw new AssertionError("hall transfer failed at "+cell+" "+w.getBlockState(cell));
                    raised++;
                }
                check(raised==78,"all 78 bars parked above the hall passage");
                var king=w.getEntitiesByClass(CityMob.class,new Box(hall).expand(20),m->m.kind==HALL.boss()).getFirst();
                go(hall.add(2,1,4));
                exerciseBoss(king,HALL,hall);
                king.kill(w);
                hand(Items.AIR,0);
                use(CityNode.TREASURE,hall.add(0,2,-7));
                check(p.getInventory().contains(new ItemStack(CityGear.CROWN)),"treasure");
                use(CityNode.BREAKER,plan.at(POWER).add(-5,1,3));
                bulb(plan.center.add(2,1,2),false,"plaza off before restoration");
                go(plan.center.add(-4,1,-5));
                hand(CityGear.ANCIENT_CRYSTAL,1);
                use(CityNode.RESTORE,plan.center.add(-6,1,0));
                bulb(plan.center.add(2,1,2),true,"restoring city powers the lamps");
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
            server.runOnServer(s->go(plan.center.add(4,-11,20)));
            ruinPhoto(c,96,0,"mine-window");
            c.runOnClient(mc->mc.options.hudHidden=true);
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
            server.runOnServer(s->{
                var base=plan.center.add(6,231,-3);
                go(base);
                for(int sign:new int[]{-1,1}) {
                    var wearer=EntityType.MANNEQUIN.create(w,SpawnReason.COMMAND);
                    wearer.refreshPositionAndAngles(base.getX()+.5+sign*.52,base.getY(),base.getZ()+2,180,0);
                    wearer.setBodyYaw(180);
                    wearer.setHeadYaw(180);
                    wearer.equipStack(EquipmentSlot.HEAD,new ItemStack(sign<0?CityGear.HELMET:CityGear.CROWN));
                    w.spawnEntity(wearer);
                }
            });
            ruinPhoto(c,0,1,"miner-headgear");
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
                var motor=plan.at(POWER).add(11,1,1);
                w.getChunk(motor);
                check(w.getBlockState(motor).get(CityGate.STEP)==CityGate.TRAVEL
                    && w.getBlockEntity(motor) instanceof CityGate.Motor saved
                    && saved.column(2)==0b11100 && saved.column(4)==0b11011,"damaged gate pattern survives reload");
                check(w.getBlockState(plan.at(HALL).add(6,12,6)).isOf(Blocks.IRON_BARS)
                    && w.isAir(plan.at(HALL).add(-6,1,6)),"hall stays raised after reload");
                p.changeGameMode(GameMode.SURVIVAL);
                hand(CityGear.ANCIENT_CRYSTAL,1);
                use(CityNode.RESTORE,plan.center.add(-6,1,0));
                check(p.getMainHandStack().isOf(CityGear.ANCIENT_CRYSTAL),"restore flag survives reload");
                use(CityNode.LIFT,plan.center.add(6,1,0));
                check(p.getBlockY()==-27,"power after reload");
                checkOldBridge();
                checkPlazaLights(true);
                check(w.getBlockState(plan.center.add(-plan.pitch/2-3,0,3)).isOf(Blocks.DARK_OAK_PLANKS),
                    "removed lamp stays removed after reload");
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
