package qa;

import java.util.*;
import net.minecraft.advancements.*;
import net.minecraft.commands.arguments.EntityAnchorArgument.Anchor;
import net.minecraft.core.*;
import net.minecraft.core.registries.*;
import net.minecraft.resources.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.stats.Stats;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.effect.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.levelgen.structure.*;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.phys.*;
import static net.minecraft.world.entity.EntitySpawnReason.COMMAND;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

/** Runs only in an isolated, fresh island. Never grants an advancement or invokes a reward function. */
public final class QuestRuntime {
    private final MinecraftServer s;
    private final ServerPlayer pl;
    private final ServerLevel w;
    private final BlockPos p;
    private final List<String> failed = new ArrayList<>();
    private int passed;

    private QuestRuntime(MinecraftServer server, ServerPlayer player, BlockPos spawn) {
        s=server; pl=player; w=s.overworld(); p=spawn.atY(214);
    }
    public static void run(MinecraftServer s, ServerPlayer player, BlockPos pos) throws Exception {
        new QuestRuntime(s,player,pos).runAll();
    }
    private static void log(String msg) {System.out.println("CSA_QUEST "+msg);}
    private static void check(boolean ok,String msg) {if(!ok)throw new AssertionError(msg);}
    private static Item item(String name) {
        return BuiltInRegistries.ITEM.getValue(ResourceLocation.withDefaultNamespace(name));
    }
    private void move(ServerLevel world, BlockPos b) {
        world.getChunkAt(b);
        if(pl.serverLevel()==world) pl.setPos(Vec3.atBottomCenterOf(b));
        else pl.teleportTo(world,b.getX()+0.5,b.getY(),b.getZ()+0.5,Set.of(),0,0,true);
        pl.setOldPosAndRot();
    }
    private void challenge(String name,String trim, Runnable setup) {
        var adv=Objects.requireNonNull(s.getAdvancements().get(ResourceLocation.parse("skyblock:challenges/"+name)),name);
        var progress=pl.getAdvancements().getOrStartProgress(adv);
        Item reward=item(trim+"_armor_trim_smithing_template");
        try {
            check(!progress.isDone(),name+" already completed");
            pl.getInventory().clearContent();
            pl.removeAllEffects();
            move(w,p);
            check(pl.getInventory().countItem(reward)==0,"reward must be absent initially");
            setup.run();
            check(progress.isDone(),"unfinished "+progress.getRemainingCriteria());
            int n=pl.getInventory().countItem(reward);
            check(n==1,trim+" reward count "+n);
            passed++;
            log("PASS "+name+" -> "+trim+" x1");
        } catch(Throwable t) {
            failed.add(name);log("FAIL "+name+" "+t+" remaining="+progress.getRemainingCriteria()); t.printStackTrace();
        } finally {
            pl.stopRiding();pl.removeAllEffects();
            pl.getInventory().clearContent();
            move(w,p);
        }
    }
    private void collect(String list) {
        for(String name:list.split(" ")) {
            ItemStack stack=item(name).getDefaultInstance();
            check(!stack.isEmpty(),name);
            pl.setItemInHand(MAIN_HAND,stack);
            pl.inventoryMenu.broadcastChanges();
        }
    }
    private void purpur() {
        pl.addEffect(new MobEffectInstance(MobEffects.LEVITATION,200,0));
        var table=p.west();
        w.setBlock(table,Blocks.CRAFTING_TABLE.defaultBlockState(),3);
        var menu=new net.minecraft.world.inventory.CraftingMenu(1,pl.getInventory(),
                net.minecraft.world.inventory.ContainerLevelAccess.create(w,table));
        for(String name: List.of("purpur_block","purpur_slab","purpur_pillar","purpur_stairs")) {
            var ingredient=switch(name) {
                case "purpur_block" -> Items.POPPED_CHORUS_FRUIT;
                case "purpur_pillar" -> Items.PURPUR_SLAB;
                default -> Items.PURPUR_BLOCK;
            };
            int[] grid=switch(name) {
                case "purpur_block" -> new int[]{1,2,4,5};
                case "purpur_slab" -> new int[]{1,2,3};
                case "purpur_pillar" -> new int[]{1,4};
                default -> new int[]{1,4,5,7,8,9};
            };
            for(int slot:grid) menu.getSlot(slot).set(ingredient.getDefaultInstance());
            var result=menu.getSlot(0);
            check(result.getItem().is(item(name)),"crafting result "+name);
            var crafted=result.remove(result.getItem().getCount());
            result.onTake(pl,crafted);
            for(int slot:grid) check(!menu.getSlot(slot).hasItem(),"ingredient must be consumed");
        }
        w.setBlock(table,Blocks.AIR.defaultBlockState(),3);
    }
    private BlockPos locate(ServerLevel level, ResourceKey<Structure> key) {
        var h=level.registryAccess().lookupOrThrow(Registries.STRUCTURE).getOrThrow(key);
        var found=level.getChunkSource().getGenerator().findNearestMapStructure(level,HolderSet.direct(h),p,100,false);
        check(found!=null,"locate "+key.location());
        BlockPos loc=found.getFirst();
        var start=level.getChunkAt(loc).getStartForStructure(h.value());
        check(start!=null && start.isValid(),"start "+key.location()+" at "+loc);
        var center=start.getPieces().getFirst().getBoundingBox().getCenter();
        level.getChunkAt(center);
        check(level.structureManager().getStructureWithPieceAt(center,h.value()).isValid(),"outside "+key.location());
        log("located "+key.location()+" "+center);
        return center;
    }
    private void kill(ServerLevel level, LivingEntity target,BlockPos there) {
        target.setPos(Vec3.atBottomCenterOf(there));
        check(level.addFreshEntity(target),"spawn "+target.getType());
        target.hurtServer(level,level.damageSources().playerAttack(pl),10000F);
        check(!target.isAlive(),"kill "+target.getType());
        target.discard();
    }
    private void fortress() {
        var n=s.getLevel(Level.NETHER);
        var a=locate(n,BuiltinStructures.FORTRESS);
        move(n,a.east());
        kill(n,EntityType.WITHER.create(n,COMMAND),a);
    }
    private void records() {
        var jukebox=p.east(2);
        for(String song:"13 cat blocks chirp far mall mellohi stal strad ward 11 wait otherside 5 pigstep relic".split(" ")) {
            w.setBlock(jukebox,Blocks.JUKEBOX.defaultBlockState(),3);
            ItemStack disc=item("music_disc_"+song).getDefaultInstance();
            pl.setItemInHand(MAIN_HAND,disc);
            pl.gameMode.useItemOn(pl,w,disc,MAIN_HAND,new BlockHitResult(jukebox.getCenter(),Direction.UP,jukebox,false));
            check(w.getBlockState(jukebox).getValue(JukeboxBlock.HAS_RECORD),"record "+song);
            w.setBlock(jukebox,Blocks.AIR.defaultBlockState(),3);
        }
    }
    private void pyramid(){
        var t=s.getStructureManager().get(ResourceLocation.parse("carpetskyadditions:desert_pyramid")).orElseThrow();
        var q=p.below(24);
        var origin=q.offset(-t.getSize().getX()/2,0,-t.getSize().getZ()/2);
        check(t.placeInWorld(w,origin,origin,new StructurePlaceSettings(),RandomSource.create(404),2),"pyramid");
        check(w.getBlockState(q).is(Blocks.BLUE_TERRACOTTA),"center");
        move(w,q.above().east());
        kill(w,EntityType.HUSK.create(w,COMMAND),q.above());
    }
    private void voyage() {
        var stat=Stats.CUSTOM.get(Stats.BOAT_ONE_CM);
        pl.awardStat(stat,2999999-pl.getStats().getValue(stat));
        CriteriaTriggers.LOCATION.trigger(pl);
        var adv=s.getAdvancements().get(ResourceLocation.parse("skyblock:challenges/sail_30km"));
        check(!pl.getAdvancements().getOrStartProgress(adv).isDone(),"reward before 30km");
        pl.awardStat(stat,1);
        CriteriaTriggers.LOCATION.trigger(pl);
    }
    private void animals() {
        var stack=Items.SPYGLASS.getDefaultInstance();
        pl.setItemInHand(MAIN_HAND,stack);
        pl.startUsingItem(MAIN_HAND);
        try {
            for(String name:"armadillo axolotl bat bee camel cat cave_spider chicken cod cow dolphin donkey endermite fox frog glow_squid goat hoglin horse llama mooshroom mule ocelot panda parrot pig polar_bear pufferfish rabbit salmon sheep silverfish sniffer spider squid strider tadpole tropical_fish turtle wolf".split(" ")) {
                var type=BuiltInRegistries.ENTITY_TYPE.getValue(ResourceLocation.withDefaultNamespace(name));
                var animal=type.create(w,COMMAND);
                animal.setPos(Vec3.atBottomCenterOf(p.south(4)));
                check(w.addFreshEntity(animal),"animal "+name);
                try {
                    pl.lookAt(Anchor.EYES,animal.getBoundingBox().getCenter());
                    pl.setOldPosAndRot();
                    CriteriaTriggers.USING_ITEM.trigger(pl,stack);
                } finally {animal.discard();}
            }
        } finally {pl.stopUsingItem();}
    }
    private void pig() {
        var pig=EntityType.PIG.create(w,COMMAND);
        pig.setPos(pl.position());
        w.addFreshEntity(pig);
        pl.setItemSlot(EquipmentSlot.HEAD,Items.PIGLIN_HEAD.getDefaultInstance());
        check(pl.startRiding(pig,true),"mount pig");
        try {kill(w,EntityType.PIGLIN_BRUTE.create(w,COMMAND),p.east());}
        finally {pl.stopRiding();pig.discard();}
    }
    private void warden() {
        var prot=w.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.PROTECTION);
        for(var e:Map.of(EquipmentSlot.HEAD,Items.NETHERITE_HELMET,EquipmentSlot.CHEST,Items.NETHERITE_CHESTPLATE,EquipmentSlot.LEGS,Items.NETHERITE_LEGGINGS,EquipmentSlot.FEET,Items.NETHERITE_BOOTS).entrySet()) {
            var piece=e.getValue().getDefaultInstance(); piece.enchant(prot,4); pl.setItemSlot(e.getKey(),piece);
        }
        pl.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE,200,3));
        var boss=EntityType.WARDEN.create(w,COMMAND);
        boss.setPos(Vec3.atBottomCenterOf(p.east()));
        w.addFreshEntity(boss);
        pl.invulnerableTime=0;
        pl.setHealth(pl.getMaxHealth());
        try {check(boss.doHurtTarget(w,pl),"warden damage");}
        finally {boss.discard();}
    }
    private void runAll() {
        Vec3 origin=pl.position();
        try {
            challenge("all_banner_patterns","sentry",()->collect("flower_banner_pattern creeper_banner_pattern skull_banner_pattern mojang_banner_pattern globe_banner_pattern piglin_banner_pattern"));
            challenge("all_light_sources","eye",()->collect("beacon conduit sea_pickle ochre_froglight verdant_froglight pearlescent_froglight glowstone jack_o_lantern lantern lava_bucket campfire redstone_lamp respawn_anchor sea_lantern shroomlight glow_berries end_rod torch furnace blast_furnace smoker candle white_candle light_gray_candle gray_candle black_candle brown_candle red_candle orange_candle yellow_candle lime_candle green_candle cyan_candle light_blue_candle blue_candle purple_candle magenta_candle pink_candle crying_obsidian soul_campfire soul_lantern soul_torch deepslate_redstone_ore redstone_ore enchanting_table ender_chest glow_lichen redstone_torch sculk_catalyst amethyst_cluster large_amethyst_bud magma_block medium_amethyst_bud brewing_stand brown_mushroom dragon_egg sculk_sensor calibrated_sculk_sensor small_amethyst_bud"));
            challenge("all_purpur_blocks_levitated","spire",this::purpur);
            challenge("play_every_music_disc","silence",this::records);
            challenge("recreate_desert_pyramid","dune",this::pyramid);
            challenge("sail_30km","coast",this::voyage);
            challenge("spyglass_at_all_animals","wild",this::animals);
            challenge("war_pigs","snout",this::pig);
            challenge("warden_hit_with_resistance","ward",this::warden);
            challenge("find_woodland_mansion","vex",()->{move(w,locate(w,BuiltinStructures.WOODLAND_MANSION)); CriteriaTriggers.LOCATION.trigger(pl);});
            challenge("kill_wither_in_fortress","rib",this::fortress);
            log("SUMMARY passed="+passed+"/11 failures="+failed);
            check(passed==11,"quest failures "+failed);
        } finally {pl.teleportTo(w,origin.x,origin.y,origin.z,Set.of(),0,0,true);}
    }
}
