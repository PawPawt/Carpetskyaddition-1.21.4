package qa;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.behavior.GiveGiftToHero;
import net.minecraft.world.entity.animal.Cat;
import net.minecraft.world.entity.npc.*;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import static net.minecraft.world.entity.EntitySpawnReason.COMMAND;

public final class TradeRuntime {
    static MinecraftServer s;
    static ServerLevel w;
    static ServerPlayer pl;
    static BlockPos q;
    static void log(String text){System.out.println("CSA_TRADE "+text);}
    static void check(boolean ok,String msg){if(!ok)throw new AssertionError(msg);}
    static boolean take(Item item){
        boolean found=false;
        for(var e:w.getEntitiesOfClass(ItemEntity.class,new AABB(q).inflate(16))){
            if(e.getItem().is(item))found=true;
            e.discard();
        }
        return found;
    }
    interface Stimulus{void apply()throws Exception;}
    static void attempt(String label,int count,Item output,Stimulus trial)throws Exception{
        take(Items.AIR);
        for(int i=1;i<=count;i++){
            trial.apply();
            if(take(output)){log("PASS "+label+" -> "+output+" attempt="+i);return;}
        }
        throw new AssertionError(label+" missing "+output);
    }
    static void cat()throws Exception{
        var cat=EntityType.CAT.spawn(w,q,COMMAND);cat.tame(pl);
        var type=Class.forName("net.minecraft.class_1451$class_3699");
        var ctor=type.getDeclaredConstructor(Cat.class);ctor.setAccessible(true);
        var goal=ctor.newInstance(cat);
        var give=type.getDeclaredMethod("method_16097");give.setAccessible(true);
        attempt("cat morning gift",1200,Items.ENCHANTED_GOLDEN_APPLE,()->{
            cat.setPos(q.getCenter());give.invoke(goal);
        });
        cat.discard();
    }
    static void heroes()throws Exception{
        var gift=new GiveGiftToHero(1);
        var give=GiveGiftToHero.class.getDeclaredMethod("method_19957",ServerLevel.class,Villager.class,LivingEntity.class);
        give.setAccessible(true);
        pl.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.HERO_OF_THE_VILLAGE,200));
        for(var job:List.of(VillagerProfession.ARMORER,VillagerProfession.TOOLSMITH,VillagerProfession.WEAPONSMITH)){
            var v=EntityType.VILLAGER.spawn(w,q,COMMAND);
            v.setVillagerData(v.getVillagerData().setProfession(job));
            attempt("hero "+job,500,Items.LAVA_BUCKET,()->give.invoke(gift,w,v,pl));v.discard();
        }
        pl.removeAllEffects();
    }
    static void leaves()throws Exception{
        attempt("flowering azalea survival block break",3000,Items.SPORE_BLOSSOM,()->{
            w.setBlock(q,Blocks.FLOWERING_AZALEA_LEAVES.defaultBlockState(),2);
            check(pl.gameMode.destroyBlock(q),"survival break");
        });
    }
    static void fishing()throws Exception{
        s.getCommands().getDispatcher().execute("fillbiome ~-7 ~-7 ~-7 ~7 ~7 ~7 minecraft:jungle",s.createCommandSourceStack().withPosition(q.getCenter()));
        w.setBlock(q,Blocks.WATER.defaultBlockState(),2);
        var rod=Items.FISHING_ROD.getDefaultInstance();
        pl.setItemInHand(InteractionHand.MAIN_HAND,rod);
        var bite=Mechanisms.field(FishingHook.class,"field_7173");
        attempt("jungle fishing hook retrieve",6500,Items.COCOA_BEANS,()->{
            var hook=new FishingHook(pl,w,0,0);
            hook.setPos(q.getCenter());w.addFreshEntity(hook);
            bite.setInt(hook,5);hook.retrieve(rod);
            for(var xp:w.getEntitiesOfClass(ExperienceOrb.class,new AABB(q).inflate(8)))xp.discard();
        });
        pl.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
    }
    static void trades()throws Exception{
        var flowers=Set.of(Items.SUNFLOWER,Items.LILAC,Items.ROSE_BUSH,Items.PEONY);
        for(boolean enable:new boolean[]{false,true}){
            s.getCommands().getDispatcher().execute("carpetskyadditions lavaFromWanderingTrader "+enable,s.createCommandSourceStack());
            var outputs=new HashSet<Item>();
            for(int i=0;i<350 && (i<35||outputs.size()<(enable?5:4));i++){
                var t=EntityType.WANDERING_TRADER.spawn(w,q.east(),COMMAND);
                t.setTradingPlayer(pl);
                for(var offer:t.getOffers()){
                    var item=offer.getResult().getItem();
                    if(!flowers.contains(item)&&item!=Items.LAVA_BUCKET)continue;
                    boolean lava=item==Items.LAVA_BUCKET;
                    check(!lava||enable,"disabled lava appeared");
                    if(!outputs.add(item))continue;
                    var a=new ItemStack(Items.EMERALD,lava?16:1);
                    var b=lava?Items.BUCKET.getDefaultInstance():ItemStack.EMPTY;
                    check(offer.getMaxUses()==(lava?1:12)&&offer.take(a,b)&&a.isEmpty()&&b.isEmpty(),"wrong consumption "+item);
                    var result=offer.assemble();t.notifyTrade(offer);
                    check(result.is(item)&&result.getCount()==1&&offer.getUses()==1&&offer.isOutOfStock()==lava,"wrong sale "+item);
                }
                t.setTradingPlayer(null);t.discard();
            }
            check(outputs.containsAll(flowers)&&outputs.contains(Items.LAVA_BUCKET)==enable,"offers "+outputs);
            log("PASS wandering traders, actual offers and costs, lava="+enable+" items="+outputs);
        }
        s.getCommands().getDispatcher().execute("carpetskyadditions lavaFromWanderingTrader false",s.createCommandSourceStack());
    }
    public static void run(MinecraftServer server,ServerPlayer player,BlockPos pos)throws Exception{
        s=server;w=s.overworld();pl=player;q=pos.atY(115);
        for(var a:BlockPos.betweenClosed(q.offset(-7,-1,-7),q.offset(7,-1,7)))w.setBlock(a,Blocks.STONE.defaultBlockState(),2);
        var landing=q.east(2).getCenter();
        check(pl.teleportTo(w,landing.x,landing.y,landing.z,Set.of(),0,0,true),"move to test platform");
        for(var job:List.<Stimulus>of(TradeRuntime::trades,TradeRuntime::cat,TradeRuntime::heroes,TradeRuntime::leaves,TradeRuntime::fishing)){
            try{job.apply();}catch(Throwable t){t.printStackTrace();log("FAIL "+t);errors.add(t.toString());}
        }
        check(errors.isEmpty(),"failures "+errors);
    }
    static List<String> errors=new ArrayList<>();
}
