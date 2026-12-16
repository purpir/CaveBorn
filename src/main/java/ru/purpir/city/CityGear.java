package ru.purpir.city;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.block.*;
import net.minecraft.component.*;
import net.minecraft.component.type.WrittenBookContentComponent;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.*;
import net.minecraft.item.equipment.EquipmentType;
import net.minecraft.item.equipment.ArmorMaterial;
import net.minecraft.item.equipment.EquipmentAssetKeys;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.registry.*;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.screen.SimpleNamedScreenHandlerFactory;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.RawFilteredPair;
import net.minecraft.text.Text;
import net.minecraft.util.*;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.*;
import net.minecraft.util.math.random.Random;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;
import ru.purpir.item.*;
import ru.purpir.screen.BagScreenHandler;
import java.util.*;

public final class CityGear {
    public static final Map<Item, Item> FOUNDRY_RECIPES = Map.of(
        Items.RAW_IRON, Items.IRON_INGOT, Items.RAW_GOLD, Items.GOLD_INGOT,
        Items.RAW_COPPER, Items.COPPER_INGOT, ModItems.RAW_VACUUMITE, ModItems.VACUUMITE_INGOT);
    public static final int FOUNDRY_YIELD = 2;

    private static final List<Item> ITEMS=new ArrayList<>();
    private static final ComponentType<Boolean> WIDE=Registry.register(Registries.DATA_COMPONENT_TYPE,
        Identifier.of("caveborn","wide_mining"),ComponentType.<Boolean>builder().codec(Codec.BOOL).packetCodec(PacketCodecs.BOOLEAN).build());

    public static final Item HELMET=armor("lamp_helmet",ModArmorMaterials.BRONZE,EquipmentType.HELMET);
    public static final Item BOOTS=armor("wallrun_boots",ModArmorMaterials.BRONZE,EquipmentType.BOOTS);
    public static final Item CROWN=armor("miner_crown",ModArmorMaterials.NETHERITE_TITANIUM,EquipmentType.HELMET);
    public static final Item PICK=gear("universal_lockpick",new Item.Settings().maxDamage(12));
    public static final Item PACK=gear("ore_pack",new Item.Settings().maxCount(1));
    public static final Item ROYAL_PICKAXE=gear("royal_pickaxe",new Item.Settings().fireproof().pickaxe(ModToolMaterials.NETHERITE_TITANIUM,2,-2.8f));
    public static final Item DRILL=gear("mechanical_drill",new Item.Settings().pickaxe(ModToolMaterials.NETHERITE_TITANIUM,1,-2.9f));
    public static final Item FUSE=part("generator_fuse"), CORE=part("drill_core"), BLUEPRINT=part("engineer_blueprint"),
        ANCIENT_CRYSTAL=part("ancient_solar_crystal"), VAULT_KEY=part("warehouse_key"),
        WARDEN_SEAL=part("warden_seal"), ENGINEER_SEAL=part("engineer_seal"), BORER_SEAL=part("borer_seal");

    private static Item armor(String id,ArmorMaterial base,EquipmentType slot) {
        var skin=RegistryKey.of(EquipmentAssetKeys.REGISTRY_KEY,Identifier.of("caveborn",id));
        var material=new ArmorMaterial(base.durability(),base.defense(),base.enchantmentValue(),base.equipSound(),
            base.toughness(),base.knockbackResistance(),base.repairIngredient(),skin);
        return gear(id,new Item.Settings().armor(material,slot));
    }

    private static Item part(String id) { return gear(id,new Item.Settings()); }
    public static boolean isCityItem(ItemStack stack) { return ITEMS.contains(stack.getItem()); }
    private static Item gear(String id,Item.Settings settings) {
        var key=RegistryKey.of(RegistryKeys.ITEM,Identifier.of("caveborn",id));
        Item gear=Registry.register(Registries.ITEM,key,new Item(settings.registryKey(key)) {
            @Override public ActionResult use(World world, PlayerEntity user, Hand hand) {
                ItemStack stack=user.getStackInHand(hand);
                if (this==PACK && hand==Hand.MAIN_HAND) {
                    if(!world.isClient()) user.openHandledScreen(new SimpleNamedScreenHandlerFactory(
                        (sync,inv,p)->new BagScreenHandler(sync,inv,stack), stack.getName()));
                    return ActionResult.SUCCESS;
                }
                if(this==ROYAL_PICKAXE && user.isSneaking()) {
                    if(!world.isClient()) {
                        boolean wide=!stack.getOrDefault(WIDE,false);
                        stack.set(WIDE,wide);
                        user.sendMessage(Text.literal(wide?"5 × 5":"3 × 3"),true);
                    }
                    return ActionResult.SUCCESS;
                }
                return super.use(world,user,hand);
            }
        });
        ITEMS.add(gear);
        return gear;
    }

    static ItemStack journal(CityPlan.District district) {
        ItemStack book=new ItemStack(Items.WRITTEN_BOOK);
        book.set(DataComponentTypes.WRITTEN_BOOK_CONTENT,new WrittenBookContentComponent(
            RawFilteredPair.of("№ "+(district.ordinal()+1)+" • ⛏"),"Арсен",0,List.of(
            RawFilteredPair.of(Text.translatable(district.key()+".journal"))),true));
        return book;
    }

    public static boolean mineral(ItemStack stack) {
        String path=Registries.ITEM.getId(stack.getItem()).getPath();
        return path.endsWith("_ore") || path.startsWith("raw_") || path.endsWith("_ingot") ||
            path.endsWith("_nugget") || path.endsWith("_crystal") || MINERALS.contains(path);
    }

    private static final Set<UUID> mining=new HashSet<>();
    private static final Set<String> MINERALS=Set.of("coal","diamond","lapis_lazuli","redstone","emerald",
        "amethyst_shard","quartz","ancient_debris","netherite_scrap");
    private static Block beam;

    private static void addSpawnEggs(ItemGroup.Entries entries) {
        for(var kind:CitizenKind.values()) entries.add(kind.spawnEgg);
    }

    static void register() {
        ItemGroupEvents.modifyEntriesEvent(ModItems.CAVEBORN_GROUP).register(entries->{
            ITEMS.forEach(entries::add);
            addSpawnEggs(entries);
        });
        ItemGroupEvents.modifyEntriesEvent(ItemGroups.SPAWN_EGGS).register(CityGear::addSpawnEggs);
        var key=RegistryKey.of(RegistryKeys.BLOCK,Identifier.of("caveborn","helmet_light"));
        // Empty chunk sections discard states marked as air, including their light.
        beam=Registry.register(Registries.BLOCK,key,new Block(AbstractBlock.Settings.create().registryKey(key)
                .dropsNothing().noCollision().nonOpaque().replaceable().luminance(s->15)) {
            @Override protected BlockRenderType getRenderType(BlockState state) { return BlockRenderType.INVISIBLE; }
            @Override protected VoxelShape getOutlineShape(BlockState state,BlockView view,BlockPos pos,ShapeContext context) {
                return VoxelShapes.empty();
            }
            @Override protected void scheduledTick(BlockState state,ServerWorld world,BlockPos pos,Random random) {
                world.removeBlock(pos,false);
            }
        });
        PlayerBlockBreakEvents.AFTER.register((world,user,pos,state,be)->{
            if (!(user instanceof ServerPlayerEntity p) || p.isSneaking() || p.isCreative() || be!=null) return;
            ItemStack tool=p.getMainHandStack();
            if ((!tool.isOf(ROYAL_PICKAXE) && !tool.isOf(DRILL)) || !state.isIn(BlockTags.PICKAXE_MINEABLE)
                    || !mining.add(p.getUuid())) return;
            try {
                int radius=tool.getOrDefault(WIDE,false)?2:1;
                Direction forward=Direction.getEntityFacingOrder(p)[0];
                Direction side=forward.getAxis().isVertical()?Direction.EAST:forward.rotateYClockwise();
                Direction up=forward.getAxis().isVertical()?Direction.NORTH:Direction.UP;
                for(int d=0;d<(tool.isOf(DRILL)?3:1);d++)
                    for(int a=-radius;a<=radius;a++) for(int b=-radius;b<=radius;b++) {
                        if(tool.isEmpty() || p.getMainHandStack()!=tool) return;
                        BlockPos next=pos.offset(side,a).offset(up,b).offset(forward,d);
                        if(!p.canInteractWithBlockAt(next,0) || !p.canModifyAt(p.getEntityWorld(),next)) continue;
                        BlockState s=world.getBlockState(next);
                        if(!s.hasBlockEntity() && s.isIn(BlockTags.PICKAXE_MINEABLE) && tool.isSuitableFor(s)
                                && s.getHardness(world,next)>=0) p.interactionManager.tryBreakBlock(next);
                    }
            } finally { mining.remove(p.getUuid()); }
        });
    }

    static void tick(ServerPlayerEntity p) {
        if(p.isSpectator() || !p.isAlive()) return;
        ServerWorld world=p.getEntityWorld();
        if(p.age%4==0 && p.getEquippedStack(EquipmentSlot.HEAD).isOf(HELMET)) {
            HitResult hit=p.raycast(5,1,false);
            BlockPos pos=BlockPos.ofFloored(hit.getPos().subtract(p.getRotationVector().multiply(.2)));
            if((world.getBlockState(pos).isOf(Blocks.AIR) || world.getBlockState(pos).isOf(Blocks.CAVE_AIR))
                && world.setBlockState(pos,beam.getDefaultState(),Block.NOTIFY_LISTENERS))
                world.scheduleBlockTick(pos,beam,13);
        }
        if(p.horizontalCollision && p.isSprinting() && !p.isOnGround() && !p.isSneaking()
            && p.getEquippedStack(EquipmentSlot.FEET).isOf(BOOTS)) {
            Vec3d dir=p.getRotationVector().multiply(1,0,1).normalize();
            p.setVelocity(dir.x*.38,Math.max(p.getVelocity().y,.07),dir.z*.38);
            p.velocityModified=true;
            p.fallDistance=0;
        }
    }
}
