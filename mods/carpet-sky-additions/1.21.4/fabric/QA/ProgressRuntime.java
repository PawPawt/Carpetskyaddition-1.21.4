package qa;
import java.util.*;
import java.nio.file.*;
import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.core.*;
import net.minecraft.core.registries.*;
import net.minecraft.resources.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.properties.*;
import com.jsorrell.carpetskyadditions.helpers.CoralSpreader;
import static net.minecraft.world.entity.EntitySpawnReason.COMMAND;

/** Checks displayed completion and recipe book state. No advancement grants or direct calls to reward functions. */
public final class ProgressRuntime {
    static void log(String m){System.out.println("CSA_PROGRESS "+m);}
    static void check(boolean ok,String m){if(!ok)throw new AssertionError(m);}
    static void hand(ServerPlayer p,ItemStack stack){
        p.setItemInHand(InteractionHand.MAIN_HAND,stack);
        p.inventoryMenu.broadcastChanges();
    }
    public static void run(MinecraftServer s,ServerPlayer p,BlockPos spawn)throws Exception{
        var w=s.overworld();
        var q=spawn.atY(148);
        p.setPos(q.getCenter());
        var cases=Files.readAllLines(Path.of("progress.txt"));
        for(String row:cases){
            var r=row.split("[|]",-1);
            if(r[2].isEmpty())continue;
            for(String input:r[2].split(",")){
                var parts=input.split("@");
                var item=BuiltInRegistries.ITEM.getValue(ResourceLocation.withDefaultNamespace(parts[0]));
                check(item!=Items.AIR,"missing inventory input "+input);
                hand(p,new ItemStack(item,Integer.parseInt(parts[1])));
            }
        }
        var reg=w.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
        var boots=Items.IRON_BOOTS.getDefaultInstance();
        boots.enchant(reg.getOrThrow(Enchantments.SOUL_SPEED),1);hand(p,boots);
        var silk=Items.IRON_PICKAXE.getDefaultInstance();
        silk.enchant(reg.getOrThrow(Enchantments.SILK_TOUCH),1);hand(p,silk);
        var legs=Items.IRON_LEGGINGS.getDefaultInstance();
        legs.enchant(reg.getOrThrow(Enchantments.SWIFT_SNEAK),1);hand(p,legs);
        var arachnid=EntityType.SPIDER.spawn(w,q,COMMAND);
        hand(p,Items.POISONOUS_POTATO.getDefaultInstance());arachnid.interact(p,InteractionHand.MAIN_HAND);
        hand(p,ItemStack.EMPTY);
        Mechanisms.s=s;Mechanisms.w=w;Mechanisms.pl=p;Mechanisms.p=q.east(4);
        Mechanisms.vex();
        var core=q.west(4);
        for(var a:BlockPos.betweenClosed(core.offset(-2,-2,-2),core.offset(2,2,2))){
            int d=core.distManhattan(a);
            if(d==1||d==2)w.setBlock(a,(d==1?Blocks.CALCITE:Blocks.SMOOTH_BASALT).defaultBlockState(),2);
        }
        w.setBlock(core,Blocks.LAVA.defaultBlockState(),2);
        for(int i=0;i<3000&&w.getBlockState(core).is(Blocks.LAVA);i++)w.getFluidState(core).randomTick(w,core,Mechanisms.rng);
        check(w.getBlockState(core).is(Blocks.BUDDING_AMETHYST),"geode setup");
        for(var type:List.of(EntityType.SPIDER,EntityType.SKELETON,EntityType.ZOMBIE,EntityType.DROWNED,EntityType.WITCH,EntityType.SHULKER)){
            var mob=type.spawn(w,q.north(3),COMMAND);
            mob.hurtServer(w,w.damageSources().playerAttack(p),1000);check(mob.isDeadOrDying(),"kill "+type);mob.discard();
        }
        var boat=EntityType.OAK_BOAT.spawn(w,q.south(2),COMMAND);
        var witch=EntityType.WITCH.spawn(w,q.south(2),COMMAND);
        check(witch.startRiding(boat,true)&&p.startRiding(boat,true),"boat");p.stopRiding();
        var camel=EntityType.CAMEL.spawn(w,q.north(4),COMMAND);
        check(p.startRiding(camel,true),"camel");p.stopRiding();p.setPos(q.getCenter());
        CriteriaTriggers.RAID_WIN.trigger(p);
        CriteriaTriggers.CURED_ZOMBIE_VILLAGER.trigger(p,EntityType.ZOMBIE_VILLAGER.create(w,COMMAND),EntityType.VILLAGER.create(w,COMMAND));
        CriteriaTriggers.BRED_ANIMALS.trigger(p,EntityType.PIG.create(w,COMMAND),EntityType.PIG.create(w,COMMAND),EntityType.PIG.create(w,COMMAND));
        CriteriaTriggers.TRADE.trigger(p,EntityType.WANDERING_TRADER.create(w,COMMAND),Items.ROSE_BUSH.getDefaultInstance());
        for(String name:List.of("desert_pyramid","desert_well","ocean_ruin_cold","ocean_ruin_warm","trail_ruins_common","trail_ruins_rare"))
            CriteriaTriggers.GENERATE_LOOT.trigger(p,ResourceKey.create(Registries.LOOT_TABLE,ResourceLocation.withDefaultNamespace("archaeology/"+name)));
        p.setPos(q.atY(-55).getCenter());p.fallDistance=0;CriteriaTriggers.TICK.trigger(p);p.setPos(q.getCenter());
        var a=q.north(7);
        var leaf=Blocks.SMALL_DRIPLEAF.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED,true).setValue(SmallDripleafBlock.HALF,DoubleBlockHalf.LOWER);
        w.setBlock(a.below(),Blocks.CLAY.defaultBlockState(),2);
        w.setBlock(a,leaf,2);w.setBlock(a.above(),leaf.setValue(BlockStateProperties.WATERLOGGED,false).setValue(SmallDripleafBlock.HALF,DoubleBlockHalf.UPPER),2);
        var dark=Mechanisms.field(Level.class,"field_9226");int prev=dark.getInt(w);
        try{
            dark.setInt(w,10);
            check(w.getMaxLocalRawBrightness(a.above())==5,"light");
            CriteriaTriggers.PLACED_BLOCK.trigger(p,a,Items.SMALL_DRIPLEAF.getDefaultInstance());
        }finally{dark.setInt(w,prev);}
        boolean found=false;
        for(int i=0;i<50000;i++){
            var b=new BlockPos((i%250-125)*72,70,(i/250-100)*72);
            if(CoralSpreader.calculateCoralSuitability(w,b)<.99)continue;
            for(var place:BlockPos.betweenClosed(b.offset(-1,0,-1),b.offset(1,0,1)))if(!b.equals(place))w.setBlock(place,Blocks.FIRE_CORAL_BLOCK.defaultBlockState(),2);
            w.setBlock(b,Blocks.CALCITE.defaultBlockState(),2);
            log("coral suitability="+CoralSpreader.calculateCoralSuitability(w,b)+" at "+b);
            CriteriaTriggers.PLACED_BLOCK.trigger(p,b,Items.CALCITE.getDefaultInstance());found=true;break;
        }
        check(found,"coral biome");
        for(var target:List.of(Level.NETHER,Level.END,Level.OVERWORLD))
            check(p.teleportTo(s.getLevel(target),q.getX(),80,q.getZ(),Set.of(),0,0,true),"teleport");
        var failed=new ArrayList<String>();int unlocks=0,overrides=0,disabled=0;
        for(String row:cases){
            var r=row.split("[|]",-1);
            var h=Objects.requireNonNull(s.getAdvancements().get(ResourceLocation.parse(r[0])),r[0]);
            var state=p.getAdvancements().getOrStartProgress(h);
            boolean expected=!r[0].equals("minecraft:nether/loot_bastion");
            if(!expected)disabled++;
            boolean ok=state.isDone()==expected;
            if(!r[3].isEmpty())for(var id:r[3].split(",")){
                var key=ResourceKey.create(Registries.RECIPE,ResourceLocation.parse(id));
                boolean known=p.getRecipeBook().contains(key);
                if(known)unlocks++;else ok=false;
            }
            if(r[1].equals("skyblock_acacia"))overrides++;
            log((ok?"PASS ":"FAIL ")+r[0]+" "+r[1]+" expected="+expected+" done="+state.isDone()+(ok?"":" remaining="+state.getRemainingCriteria()));
            if(!ok)failed.add(r[0]);
        }
        log("SUMMARY checked="+cases.size()+" disabled="+disabled+" overrides="+overrides+" recipe unlocks="+unlocks+" failed="+failed);
        check(failed.isEmpty()&&unlocks==25&&disabled==1,"progress failures "+failed);
    }
}
