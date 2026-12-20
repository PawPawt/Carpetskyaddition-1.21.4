package qa;
import java.util.*;
import java.lang.reflect.*;
import com.jsorrell.carpetskyadditions.helpers.*;
import com.jsorrell.carpetskyadditions.fakes.VexInterface;
import com.jsorrell.carpetskyadditions.gen.*;
import com.jsorrell.carpetskyadditions.gen.feature.*;
import com.jsorrell.carpetskyadditions.settings.SkyAdditionsSettings;
import com.jsorrell.carpetskyadditions.advancements.predicates.SkyAdditionsLootItemEntityPropertyCondition;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.core.*;
import net.minecraft.core.registries.*;
import net.minecraft.resources.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.alchemy.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.npc.*;
import net.minecraft.world.entity.projectile.ThrownPotion;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.storage.loot.*;
import net.minecraft.world.level.storage.loot.parameters.*;
import net.minecraft.world.level.levelgen.structure.*;
import net.minecraft.world.level.levelgen.structure.templatesystem.*;
import net.minecraft.world.phys.*;
import net.minecraft.world.effect.*;
import static net.minecraft.world.entity.EntitySpawnReason.COMMAND;

final class Mechanisms {
    static MinecraftServer s;
    static ServerPlayer pl;
    static ServerLevel w;
    static BlockPos p;
    static RandomSource rng=RandomSource.create(1984);
    static List<String> bad=new ArrayList<>();
    static void check(boolean test,String msg){if(!test) throw new AssertionError(msg);}
    interface Work{void run() throws Exception;}
    static void test(String name,Work work){
        try{work.run();System.out.println("CSA_TEST verified "+name);}
        catch(Throwable ex){bad.add(name);System.out.println("CSA_TEST mismatch "+name+" "+ex);ex.printStackTrace();}
    }
    static Object call(Class<?> type,Object obj,String name,Object... args)throws Exception{
        for(var m:type.getDeclaredMethods())if(m.getName().equals(name)&&m.getParameterCount()==args.length){
            m.setAccessible(true);return m.invoke(obj,args);
        }throw new NoSuchMethodException(type+" "+name);
    }
    static Field field(Class<?> type,String name)throws Exception{var f=type.getDeclaredField(name);f.setAccessible(true);return f;}
    static int dropped(ServerLevel l,BlockPos q,Item item){
        return l.getEntitiesOfClass(ItemEntity.class,new AABB(q).inflate(4)).stream().filter(e->e.getItem().is(item)).mapToInt(e->e.getItem().getCount()).sum();
    }
    static void rule(String name,String value)throws Exception{
        s.getCommands().getDispatcher().execute("carpetskyadditions "+name+" "+value,s.createCommandSourceStack());
    }
    static void run(MinecraftServer server,ServerPlayer player,BlockPos spawn)throws Exception{
        s=server;pl=player;w=s.overworld();p=spawn.offset(0,54,0);
        test("Carpet renewableSponges and piglinsSpawningInBastions",()->check(carpet.CarpetSettings.renewableSponges && carpet.CarpetSettings.piglinsSpawningInBastions,"Carpet defaults"));
        test("splash/lingering thick potion and no_splash",Mechanisms::potions);
        test("dispenser converts stone and returns a glass bottle",Mechanisms::dispense);
        test("lightning bolt through a lightning rod",Mechanisms::bolt);
        test("allayableVexes + minecart comparator",Mechanisms::vex);
        test("tallFlowersFromWanderingTrader + lavaFromWanderingTrader",Mechanisms::trade);
        test("wanderingTraderSpawnRate + maxWanderingTraderSpawnChance",Mechanisms::timers);
        test("renewableHeartsOfTheSea",Mechanisms::dolphin);
        test("renewableEchoShards bat and dolphin",Mechanisms::echo);
        test("foxesSpawnWithSweetBerriesChance + sniffersFromDrowneds",Mechanisms::spawn);
        test("suspiciousSniffers iron and no_iron",Mechanisms::sniffer);
        test("rammingWart",Mechanisms::goat);
        test("coralErosion sand and red sand",Mechanisms::sand);
        test("spreadingCoral",Mechanisms::coral);
        test("hugeMushroomsSpreadMycelium",Mechanisms::mushroom);
        test("renewableNetherrack",Mechanisms::nether);
        test("gatewaysSpawnChorus",Mechanisms::chorus);
        test("desert pyramid structure predicate positive and negative",Mechanisms::pyramid);
        test("renewableDragonHeads",Mechanisms::head);
        test("shulkerSpawnsOnDragonKill",Mechanisms::shulker);
        test("entity loot 7 tables",Mechanisms::entities);
        test("gift, bartering, fishing, leaves 7 tables",Mechanisms::gifts);
        extra();
        check(bad.isEmpty(),"mechanism failures "+bad);
    }
    static void potions()throws Exception{
        var q=p.east(5);
        for(int mode=0;mode<3;mode++){
            rule("renewableDeepslate",mode==0?"no_splash":"true");
            w.setBlock(q,Blocks.STONE.defaultBlockState(),2);
            var stack=PotionContents.createItemStack(mode==2?Items.LINGERING_POTION:Items.SPLASH_POTION,Potions.THICK);
            var thrown=new ThrownPotion(w,pl,stack);
            thrown.setPos(q.getCenter());
            call(ThrownPotion.class,thrown,"method_7488",new BlockHitResult(q.getCenter(),Direction.UP,q,false));
            if(mode==2){
                var clouds=w.getEntitiesOfClass(AreaEffectCloud.class,new AABB(q).inflate(2));
                check(clouds.size()==1&&clouds.get(0).getOwner()==pl,"cloud owner");
                var cloud=clouds.get(0);
                for(int i=0;i<9;i++){cloud.tickCount++;cloud.tick();}
                check(w.getBlockState(q).is(Blocks.STONE),"cloud wait");
                cloud.tickCount++;cloud.tick();cloud.discard();
            }
            check(w.getBlockState(q).is(mode==0?Blocks.STONE:Blocks.DEEPSLATE),"potion mode "+mode);
        }
    }
    static void vex(){
        var v=EntityType.VEX.spawn(w,p,COMMAND);
        var cart=EntityType.MINECART.spawn(w,p,COMMAND);v.startRiding(cart,true);
        var a=((VexInterface)v).getAllayer();
        net.minecraft.world.level.gameevent.GameEventListener listener=a.getGameEventHandler().getListener();
        var notePos=p.north(2);
        for(int i=0;i<5;i++){
            a.tick();
            check(new SkyAdditionsMinecartComparatorLogic().getComparatorValue(cart,Blocks.DETECTOR_RAIL.defaultBlockState(),p)==a.getNextNote(),"comparator");
            w.setBlock(notePos,Blocks.NOTE_BLOCK.defaultBlockState().setValue(NoteBlock.NOTE,a.getNextNote()),2);
            check(!listener.handleGameEvent(w,GameEvent.BLOCK_PLACE,GameEvent.Context.of(pl),notePos.getCenter()),"irrelevant event");
            check(listener.handleGameEvent(w,GameEvent.NOTE_BLOCK_PLAY,GameEvent.Context.of(pl),notePos.getCenter()),"note");
        }
        a.tick();check(v.isRemoved()&&a.isVexAllayed()&&!w.getEntitiesOfClass(net.minecraft.world.entity.animal.allay.Allay.class,new AABB(p).inflate(4)).isEmpty(),"converted");
    }
    static void trade()throws Exception{
        var t=EntityType.WANDERING_TRADER.create(w,COMMAND);
        var base=VillagerTrades.WANDERING_TRADER_TRADES;
        var map=WanderingTraderHelper.getTrades();
        check(map.get(1).length==base.get(1).length+4&&map.get(2).length==base.get(2).length,"trade counts");
        Set<Item> flowers=new HashSet<>();
        for(int i=base.get(1).length;i<map.get(1).length;i++){
            var offer=map.get(1)[i].getOffer(t,rng);flowers.add(offer.getResult().getItem());
            check(offer.getBaseCostA().getCount()==1&&offer.getResult().getCount()==1&&offer.getMaxUses()==12,"flower price");
        }
        check(flowers.equals(Set.of(Items.SUNFLOWER,Items.LILAC,Items.ROSE_BUSH,Items.PEONY)),"flower types");
        rule("lavaFromWanderingTrader","true");
        var lava=WanderingTraderHelper.getTrades().get(2)[base.get(2).length].getOffer(t,rng);
        check(lava.getCostA().is(Items.EMERALD)&&lava.getCostA().getCount()==16&&lava.getCostB().is(Items.BUCKET)&&lava.getResult().is(Items.LAVA_BUCKET)&&lava.getMaxUses()==1&&lava.getPriceMultiplier()==0.05f,"lava price");
        rule("lavaFromWanderingTrader","false");
    }
    static void timers()throws Exception{
        var sp=new WanderingTraderSpawner((net.minecraft.world.level.storage.ServerLevelData)w.getLevelData());
        var type=sp.getClass();
        try{
            rule("wanderingTraderSpawnRate","6000");rule("maxWanderingTraderSpawnChance","0.2");
            var delay=field(type,"field_17729");var tick=field(type,"field_17728");var chance=field(type,"field_17730");
            delay.setInt(sp,24000);sp.tick(w,true,true);
            check(delay.getInt(sp)==6000&&tick.getInt(sp)==1199,"delay");
            delay.setInt(sp,1);tick.setInt(sp,1);chance.setInt(sp,200);
            sp.tick(w,true,true);
            check(delay.getInt(sp)==6000&&(chance.getInt(sp)==200||chance.getInt(sp)==25),"spawn cap");
        }finally{rule("wanderingTraderSpawnRate","24000");rule("maxWanderingTraderSpawnChance","0.075");}
    }
    static void dolphin()throws Exception{
        var d=EntityType.DOLPHIN.create(w,COMMAND);var q=p.west(10);
        d.setPos(Vec3.atBottomCenterOf(q));d.setAirSupply(500);
        w.setBlock(q.below(),Blocks.SAND.defaultBlockState(),2);
        var goals=(net.minecraft.world.entity.ai.goal.GoalSelector)field(Mob.class,"field_6201").get(d);
        net.minecraft.world.entity.ai.goal.Goal goal=goals.getAvailableGoals().stream().map(g->g.getGoal()).filter(g->g instanceof DolphinFindHeartGoal).findFirst().orElseThrow();
        for(int i=0;i<700&&d.getMainHandItem().isEmpty();i++){
            d.setGotFish(true);d.setTreasurePos(q);check(goal.canUse(),"fish");
            for(int j=0;j<12;j++)goal.tick();
        }
        check(d.getMainHandItem().is(Items.HEART_OF_THE_SEA),"dolphin loot");
    }
    static void echo()throws Exception{
        var ward=EntityType.WARDEN.create(w,COMMAND);var q=p.north(9);ward.setPos(q.east(3).getCenter());
        for(var t:List.of(EntityType.BAT,EntityType.DOLPHIN)){
            LivingEntity target=t.create(w,COMMAND);target.setPos(q.getCenter());target.setHealth(1);
            call(net.minecraft.world.entity.ai.behavior.warden.SonicBoom.class,null,"method_43265",ward,w,target);
        }
        check(dropped(w,q,Items.ECHO_SHARD)==2,"echo shards");
    }
    static void spawn()throws Exception{
        rule("foxesSpawnWithSweetBerriesChance","1");
        var fox=EntityType.FOX.create(w,COMMAND);
        for(int i=0;i<300&&fox.getMainHandItem().isEmpty();i++)call(fox.getClass(),fox,"method_5964",rng,w.getCurrentDifficultyAt(p));
        rule("foxesSpawnWithSweetBerriesChance","0.2");
        check(fox.getMainHandItem().is(Items.SWEET_BERRIES),"fox berries");
        for(int i=0;i<3000;i++){
            var d=EntityType.DROWNED.create(w,COMMAND);d.setPos(p.getCenter());d.finalizeSpawn(w,w.getCurrentDifficultyAt(p),COMMAND,null);
            if(d.getOffhandItem().is(Items.SNIFFER_EGG))return;
        }
        throw new AssertionError("drowned egg");
    }
    static void sniffer()throws Exception{
        var d=EntityType.SNIFFER.create(w,COMMAND);d.setPos(p.south(10).getCenter());
        var q=(BlockPos)call(d.getClass(),d,"method_51508");
        w.setBlock(q.below(),Blocks.SAND.defaultBlockState(),2);
        for(String opt:List.of("no_iron","true")){
            rule("suspiciousSniffers",opt);
            call(d.getClass(),d,"method_49142");
            check(dropped(w,q,Items.IRON_NUGGET)==(opt.equals("true")?1:0),"sniffer nugget "+opt);
        }
    }
    static void goat()throws Exception{
        var q=p.north(17);var g=EntityType.GOAT.create(w,COMMAND);g.setPos(q.getCenter());g.setDeltaMovement(1,0,0);
        w.setBlock(q.east(),Blocks.NETHER_WART_BLOCK.defaultBlockState(),2);
        var ram=new net.minecraft.world.entity.ai.behavior.RamTarget(t->net.minecraft.util.valueproviders.UniformInt.of(1,2),net.minecraft.world.entity.ai.targeting.TargetingConditions.forCombat(),1f,t->1.0,t->net.minecraft.sounds.SoundEvents.GOAT_RAM_IMPACT,t->net.minecraft.sounds.SoundEvents.GOAT_HORN_BREAK);
        call(ram.getClass(),ram,"method_36281",w,g,0L);
        int n=dropped(w,q,Items.NETHER_WART);
        check(n>=1&&n<=2&&w.getBlockState(q.east()).isAir(),"wart count "+n);
    }
    static void sand(){
        for(boolean fire:List.of(false,true)){
            var q=p.south(fire?20:30);
            w.setBlock(q.below(),Blocks.CLAY.defaultBlockState(),2);
            w.setBlock(q,(fire?Blocks.DEAD_FIRE_CORAL_FAN:Blocks.DEAD_BRAIN_CORAL).defaultBlockState().setValue(BlockStateProperties.WATERLOGGED,true),2);
            w.setBlock(q.east(),Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL,4),2);
            w.getBlockState(q).tick(w,q,rng);
            check(dropped(w,q,fire?Items.RED_SAND:Items.SAND)==1,"sand "+fire);
        }
    }
    static void coral(){
        var q=p.west(18);
        w.setBlock(q,Blocks.CALCITE.defaultBlockState(),2);
        for(var a:BlockPos.betweenClosed(q.offset(-1,0,-1),q.offset(1,0,1)))if(!a.equals(q))w.setBlock(a,Blocks.FIRE_CORAL_BLOCK.defaultBlockState(),2);
        check(CoralSpreader.isConvertible(w,q),"eight corals");
        for(int i=0;i<4000&&w.getBlockState(q).is(Blocks.CALCITE);i++)w.getBlockState(q).randomTick(w,q,rng);
        check(w.getBlockState(q).is(Blocks.FIRE_CORAL_BLOCK),"calcite spread");
    }
    static void mushroom(){
        var q=p.east(20);
        for(var a:BlockPos.betweenClosed(q.offset(-7,-1,-7),q.offset(7,-1,7)))w.setBlock(a,Blocks.DIRT.defaultBlockState(),2);
        var f=w.registryAccess().lookupOrThrow(Registries.CONFIGURED_FEATURE).getValue(ResourceLocation.parse("minecraft:huge_brown_mushroom"));
        check(f.place(w,w.getChunkSource().getGenerator(),rng,q),"mushroom feature");
        check(BlockPos.betweenClosedStream(q.offset(-7,-1,-7),q.offset(7,-1,7)).anyMatch(a->w.getBlockState(a).is(Blocks.MYCELIUM)),"mycelium");
    }
    static void nether(){
        var n=s.getLevel(Level.NETHER);var q=new BlockPos(500,74,500);
        var r=n.getPortalForcer().createPortal(q,Direction.Axis.X).orElseThrow();
        long count=BlockPos.betweenClosedStream(r.minCorner.offset(-6,-2,-6),r.minCorner.offset(6,2,6)).filter(a->Set.of(Blocks.NETHERRACK,Blocks.CRIMSON_NYLIUM,Blocks.WARPED_NYLIUM).contains(n.getBlockState(a).getBlock())).count();
        check(count==8,"portal skirt "+count);
    }
    static void chorus()throws Exception{
        var e=s.getLevel(Level.END);
        var q=(BlockPos)call(net.minecraft.world.level.block.entity.TheEndGatewayBlockEntity.class,null,"method_31699",e,new BlockPos(96,70,96));
        check(BlockPos.betweenClosedStream(q.offset(-16,-16,-16),q.offset(16,23,16)).anyMatch(a->e.getBlockState(a).is(Blocks.CHORUS_PLANT)),"chorus island");
    }
    static void pyramid(){
        var temp=s.getStructureManager().get(ResourceLocation.parse("carpetskyadditions:desert_pyramid")).orElseThrow();
        var q=p.above(34);var origin=q.offset(-temp.getSize().getX()/2,0,-temp.getSize().getZ()/2);
        var husk=EntityType.HUSK.create(w,COMMAND);husk.setPos(Vec3.atBottomCenterOf(q.above()));
        var json=com.google.gson.JsonParser.parseString("{\"entity\":\"this\",\"predicate\":{\"stepping_on\":{\"is_desert_pyramid_blue_terracotta\":true}}}");
        var pred=SkyAdditionsLootItemEntityPropertyCondition.CODEC.codec().parse(com.mojang.serialization.JsonOps.INSTANCE,json).getOrThrow();
        var ctx=net.minecraft.advancements.critereon.EntityPredicate.createContext(pl,husk);
        w.setBlock(q,Blocks.BLUE_TERRACOTTA.defaultBlockState(),2);
        check(!pred.test(ctx),"single blue block must fail");
        check(temp.placeInWorld(w,origin,origin,new StructurePlaceSettings(),rng,2),"place pyramid");
        check(pred.test(ctx),"whole pyramid must pass");
    }
    static void head()throws Exception{
        var d=EntityType.ENDER_DRAGON.create(w,COMMAND);var q=p.above(79);d.setPos(q.getCenter());
        var c=EntityType.CREEPER.create(w,COMMAND);c.thunderHit(w,EntityType.LIGHTNING_BOLT.create(w,COMMAND));
        call(d.getClass(),d,"method_6099",w,w.damageSources().mobAttack(c),true);
        d.dragonDeathTime=199;call(d.getClass(),d,"method_6108");
        check(dropped(w,q,Items.DRAGON_HEAD)==1,"dragon head");
    }
    static void shulker()throws Exception{
        var e=s.getLevel(Level.END);var fight=e.getDragonFight();var q=new BlockPos(0,70,0);
        var d=EntityType.ENDER_DRAGON.create(e,COMMAND);
        field(fight.getClass(),"field_13114").set(fight,true);
        field(fight.getClass(),"field_13116").set(fight,d.getUUID());
        field(fight.getClass(),"field_13117").set(fight,q);
        fight.setDragonKilled(d);
        check(!e.getEntitiesOfClass(net.minecraft.world.entity.monster.Shulker.class,new AABB(q).inflate(10)).isEmpty(),"shulker");
    }
    static LootParams kills(ServerLevel l,Entity target,Entity killer,Vec3 origin){
        return new LootParams.Builder(l).withParameter(LootContextParams.ORIGIN,origin).withParameter(LootContextParams.THIS_ENTITY,target).withParameter(LootContextParams.ATTACKING_ENTITY,killer).withParameter(LootContextParams.LAST_DAMAGE_PLAYER,pl).withParameter(LootContextParams.DAMAGE_SOURCE,l.damageSources().playerAttack(pl)).create(LootContextParamSets.ENTITY);
    }
    static int samples(String id,LootParams params,Item item,int n){
        var table=s.reloadableRegistries().getLootTable(ResourceKey.create(Registries.LOOT_TABLE,ResourceLocation.parse("minecraft:"+id)));
        int max=0;
        for(int i=0;i<n;i++)for(var stack:table.getRandomItems(params,rng))if(stack.is(item))max=Math.max(max,stack.getCount());
        return max;
    }
    static void entities(){
        var x=EntityType.ENDERMAN.create(w,COMMAND);
        var sword=Items.DIAMOND_SWORD.getDefaultInstance();
        sword.enchant(w.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(net.minecraft.world.item.enchantment.Enchantments.LOOTING),3);
        pl.setItemInHand(InteractionHand.MAIN_HAND,sword);
        var params=kills(w,x,pl,p.getCenter());
        check(samples("entities/enderman",params,Items.ENDER_PEARL,128)>1,"looting pearls");
        for(var b:List.of(Blocks.LARGE_FERN,Blocks.TALL_GRASS)){
            x.setCarriedBlock(b.defaultBlockState());check(samples("entities/enderman",params,b.asItem(),1)==1,"carried plant");
        }
        var z=EntityType.ZOGLIN.create(w,COMMAND);
        check(samples("entities/zoglin",kills(w,z,pl,p.getCenter()),Items.PIGLIN_BANNER_PATTERN,1)==1,"zoglin");
        var b=EntityType.PIGLIN_BRUTE.create(w,COMMAND);
        check(samples("entities/piglin_brute",kills(w,b,pl,p.getCenter()),Items.ANCIENT_DEBRIS,500)>0,"brute");
        var mite=EntityType.ENDERMITE.create(w,COMMAND);
        var mt=kills(w,mite,pl,p.getCenter());
        check(samples("entities/endermite",mt,Items.ELYTRA,100)==0,"unbuffed mite");
        mite.addEffect(new MobEffectInstance(MobEffects.LEVITATION,100));mite.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING,100));
        check(samples("entities/endermite",mt,Items.ELYTRA,500)==1,"elytra");
        var spider=EntityType.SPIDER.create(w,COMMAND);var archer=EntityType.SKELETON.create(w,COMMAND);archer.startRiding(spider,true);
        check(samples("entities/spider",kills(w,spider,pl,p.getCenter()),Items.COBWEB,1)==1,"spider jockey");
        check(samples("entities/skeleton",kills(w,archer,pl,p.getCenter()),Items.COBWEB,1)==1,"skeleton jockey");
        var loc=w.findNearestMapStructure(net.minecraft.tags.StructureTags.EYE_OF_ENDER_LOCATED,w.getSharedSpawnPos(),100,false);
        var st=w.getChunkAt(loc).getStartForStructure(w.registryAccess().lookupOrThrow(Registries.STRUCTURE).getValueOrThrow(BuiltinStructures.STRONGHOLD));
        var q=st.getPieces().getFirst().getBoundingBox().getCenter();w.getChunkAt(q);
        check(samples("entities/creeper",kills(w,EntityType.CREEPER.create(w,COMMAND),archer,q.getCenter()),Items.MUSIC_DISC_OTHERSIDE,512)>0,"creeper disc");
    }
    static void gifts()throws Exception{
        var q=p.above(10);var ctx=new LootParams.Builder(w).withParameter(LootContextParams.ORIGIN,q.getCenter()).withParameter(LootContextParams.THIS_ENTITY,pl).create(LootContextParamSets.GIFT);
        for(String id:List.of("armorer","toolsmith","weaponsmith"))check(samples("gameplay/hero_of_the_village/"+id+"_gift",ctx,Items.LAVA_BUCKET,500)>0,id);
        check(samples("gameplay/cat_morning_gift",ctx,Items.ENCHANTED_GOLDEN_APPLE,1000)>0,"cat");
        check(samples("gameplay/piglin_bartering",ctx,Items.GILDED_BLACKSTONE,4000)>0,"barter");
        var blocks=new LootParams.Builder(w).withParameter(LootContextParams.ORIGIN,q.getCenter()).withParameter(LootContextParams.TOOL,ItemStack.EMPTY).withParameter(LootContextParams.BLOCK_STATE,Blocks.FLOWERING_AZALEA_LEAVES.defaultBlockState()).create(LootContextParamSets.BLOCK);
        check(samples("blocks/flowering_azalea_leaves",blocks,Items.SPORE_BLOSSOM,5000)>0,"spore blossom");
        s.getCommands().getDispatcher().execute("fillbiome ~-5 ~-5 ~-5 ~5 ~5 ~5 minecraft:jungle",s.createCommandSourceStack().withPosition(q.getCenter()));
        var fish=new LootParams.Builder(w).withParameter(LootContextParams.ORIGIN,q.getCenter()).withParameter(LootContextParams.TOOL,Items.FISHING_ROD.getDefaultInstance()).create(LootContextParamSets.FISHING);
        check(samples("gameplay/fishing/junk",fish,Items.COCOA_BEANS,500)>0,"cocoa");
    }
    static void extra()throws Exception{
        test("drowned replaces turtle egg at original target",Mechanisms::egg);
        test("Swift Sneak enchanting table warden proximity",Mechanisms::swift);
        test("spreadingSmallDripleaves light=5",Mechanisms::dripleaves);
        test("generateAncientCityPortals + city disc",Mechanisms::ancient);
        test("generateMagmaCubeSpawners + bastion disc",Mechanisms::bastion);
        test("suspiciousSniffers archaeology",Mechanisms::archaeology);
        test("generateRandomEndGateways",Mechanisms::gateway);
        test("26 original recipe inputs and outputs",Mechanisms::recipes);
        test("11 armor trim reward functions",Mechanisms::rewards);
        test("Enderman tall grass and large fern placement",Mechanisms::plants);
        test("trader desert camel and plains llamas",Mechanisms::traderType);
        test("blazeToBreeze + named exception",Mechanisms::blaze);
        test("paleBlossomCreakingHeart",Mechanisms::heart);
        test("generateTrialChambers and breeze rod",Mechanisms::trial);
    }
    static void dripleaves()throws Exception{
        var q=p.offset(5,150,5);
        for(var a:BlockPos.betweenClosed(q.offset(-4,0,-4),q.offset(4,0,4))){
            w.setBlock(a.below(),Blocks.CLAY.defaultBlockState(),2);
            w.setBlock(a,Blocks.WATER.defaultBlockState(),2);
        }
        var leaf=Blocks.SMALL_DRIPLEAF.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED,true).setValue(SmallDripleafBlock.HALF,DoubleBlockHalf.LOWER);
        w.setBlock(q,leaf,2);w.setBlock(q.above(),leaf.setValue(BlockStateProperties.WATERLOGGED,false).setValue(SmallDripleafBlock.HALF,DoubleBlockHalf.UPPER),2);
        var dark=field(Level.class,"field_9226");int prev=dark.getInt(w);
        try{
            dark.setInt(w,9);check(!SmallDripleafSpreader.canSpreadFrom(leaf,w,q),"too bright");
            dark.setInt(w,10);check(SmallDripleafSpreader.canSpreadFrom(leaf,w,q),"cannot start at "+w.getMaxLocalRawBrightness(q.above()));
            for(int i=0;i<500;i++)leaf.randomTick(w,q,rng);
            check(BlockPos.betweenClosedStream(q.offset(-4,0,-4),q.offset(4,0,4)).filter(a->w.getBlockState(a).is(Blocks.SMALL_DRIPLEAF)).count()>1,"new leaves");
        }finally{dark.setInt(w,prev);}
    }
    static StructureStart find(ServerLevel l,ResourceKey<Structure> key,BlockPos at){
        var holder=l.registryAccess().lookupOrThrow(Registries.STRUCTURE).getOrThrow(key);
        var found=l.getChunkSource().getGenerator().findNearestMapStructure(l,HolderSet.direct(holder),at,120,false);
        check(found!=null,"no structure "+key);
        var start=l.getChunkAt(found.getFirst()).getStartForStructure(holder.value());
        if(start==null)start=l.structureManager().getStructureAt(found.getFirst(),holder.value());
        check(start!=null&&start.isValid(),"invalid "+key);return start;
    }
    static String pieceId(StructurePiece pc){
        if(pc instanceof PoolElementStructurePiece pp&&pp.getElement() instanceof net.minecraft.world.level.levelgen.structure.pools.SinglePoolElement el){
            return ((com.jsorrell.carpetskyadditions.mixin.SinglePoolElementAccessor)el).getTemplate().left().map(ResourceLocation::getPath).orElse("");
        }
        return "";
    }
    static void disc(ServerLevel l,BlockPos pos,Item disc){
        l.getChunkAt(pos);
        var ctx=kills(l,EntityType.CREEPER.create(l,COMMAND),EntityType.SKELETON.create(l,COMMAND),pos.getCenter());
        check(samples("entities/creeper",ctx,disc,500)>0,"missing disc "+disc);
    }
    static void ancient(){
        var start=find(w,BuiltinStructures.ANCIENT_CITY,p);
        var piece=start.getPieces().stream().filter(pc->pieceId(pc).startsWith("ancient_city/city_center/city_center")).findFirst().orElseThrow();
        var b=piece.getBoundingBox();int frame=0,shriek=0;
        for(var a:BlockPos.betweenClosed(b.minX(),b.minY(),b.minZ(),b.maxX(),b.maxY(),b.maxZ())){
            var state=w.getBlockState(a);if(state.is(Blocks.REINFORCED_DEEPSLATE))frame++;
            if(state.is(Blocks.SCULK_SHRIEKER)&&state.getValue(SculkShriekerBlock.CAN_SUMMON))shriek++;
        }
        check(frame==56&&shriek==1,"frame="+frame+" shriek="+shriek);
        disc(w,b.getCenter(),Items.DISC_FRAGMENT_5);
    }
    static void bastion()throws Exception{
        var n=s.getLevel(Level.NETHER);
        rule("generateMagmaCubeSpawners","true");
        try{
            for(int j=1;j<=42;j++){
                var start=find(n,BuiltinStructures.BASTION_REMNANT,new BlockPos(j*1800,65,900));
                for(var pc:start.getPieces())if(pieceId(pc).equals("bastion/treasure/bases/lava_basin")){
                    var b=pc.getBoundingBox();
                    for(var a:BlockPos.betweenClosed(b.minX(),b.minY(),b.minZ(),b.maxX(),b.maxY(),b.maxZ())){
                        if(n.getBlockState(a).is(Blocks.SPAWNER)&&n.getBlockEntity(a).saveWithoutMetadata(n.registryAccess()).toString().contains("minecraft:magma_cube")){
                            disc(n,a,Items.MUSIC_DISC_PIGSTEP);return;
                        }
                    }
                    throw new AssertionError("treasure basin without magma cube spawner");
                }
            }
            throw new AssertionError("no treasure variant");
        }finally{rule("generateMagmaCubeSpawners","false");}
    }
    static void archaeology()throws Exception{
        var start=find(w,BuiltinStructures.DESERT_PYRAMID,p);
        var a=start.getPieces().getFirst().getBoundingBox().getCenter();
        var d=EntityType.SNIFFER.create(w,COMMAND);d.setPos(a.getCenter());
        var q=((BlockPos)call(d.getClass(),d,"method_51508")).below();
        w.setBlock(q.below(),Blocks.SANDSTONE.defaultBlockState(),2);w.setBlock(q,Blocks.SAND.defaultBlockState(),2);
        for(int i=0;i<500&&w.getBlockState(q).is(Blocks.SAND);i++)call(d.getClass(),d,"method_49142");
        check(w.getBlockState(q).is(Blocks.SUSPICIOUS_SAND)&&w.getBlockEntity(q).saveWithoutMetadata(w.registryAccess()).toString().contains("archaeology/desert"),"archaeology loot");
    }
    static void gateway()throws Exception{
        var e=s.getLevel(Level.END);
        var gen=e.getChunkSource().getGenerator();
        var feature=e.registryAccess().lookupOrThrow(Registries.PLACED_FEATURE).getValue(ResourceLocation.parse("minecraft:end_gateway_return"));
        var steps=((com.jsorrell.carpetskyadditions.mixin.ChunkGeneratorAccessor)gen).getFeaturesPerStep().get();
        var step=4;int index=steps.get(step).indexMapping().applyAsInt(feature);
        check(steps.get(step).features().get(index)==feature,"gateway feature index");
        var rand=new net.minecraft.world.level.levelgen.WorldgenRandom(new net.minecraft.world.level.levelgen.XoroshiroRandomSource(0));
        rule("generateRandomEndGateways","true");
        int candidates=0;
        try{
            for(int x=200;x<650 && candidates<6;x++)for(int z=200;z<650;z++){
                long seed=rand.setDecorationSeed(e.getSeed(),x*16,z*16);
                rand.setFeatureSeed(seed,index,step);
                if(rand.nextFloat()>=1.0F/700.0F)continue;
                int bx=x*16+rand.nextInt(16),bz=z*16+rand.nextInt(16);
                if(!gen.getBiomeSource().getNoiseBiome(bx>>2,16,bz>>2,e.getChunkSource().randomState().sampler()).is(net.minecraft.world.level.biome.Biomes.END_HIGHLANDS))continue;
                var chunk=e.getChunk(x,z);
                if(chunk.getBlockEntitiesPos().stream().anyMatch(a->e.getBlockState(a).is(Blocks.END_GATEWAY)))return;
                if(++candidates>=6)break;
            if(candidates>5)break;
            }
            throw new AssertionError("no return gateway, candidates "+candidates);
        }finally{rule("generateRandomEndGateways","false");}
    }

    static Item item(String id){return BuiltInRegistries.ITEM.getValue(ResourceLocation.parse("minecraft:"+id));}
    @SuppressWarnings({"rawtypes","unchecked"})
    static void recipes(){
        String[] fixtures={"minecraft:netherite_upgrade_smithing_template netherite_upgrade_smithing_template 2 3 diamond netherite_upgrade_smithing_template diamond diamond netherrack diamond diamond diamond diamond",
            "calcite_from_blasting_diorite calcite 1 0 diorite",
            "coal_ore coal_ore 1 3 air coal air coal stone coal air coal air",
            "copper_ore copper_ore 1 3 air copper_block air copper_block stone copper_block air copper_block air",
            "deepslate_coal_ore deepslate_coal_ore 1 3 air coal air coal deepslate coal air coal air",
            "deepslate_copper_ore deepslate_copper_ore 1 3 air copper_block air copper_block deepslate copper_block air copper_block air",
            "deepslate_diamond_ore deepslate_diamond_ore 1 3 air diamond air diamond deepslate diamond air diamond air",
            "deepslate_emerald_ore deepslate_emerald_ore 1 3 air emerald air emerald deepslate emerald air emerald air",
            "deepslate_gold_ore deepslate_gold_ore 1 3 air gold_ingot air gold_ingot deepslate gold_ingot air gold_ingot air",
            "deepslate_iron_ore deepslate_iron_ore 1 3 air iron_ingot air iron_ingot deepslate iron_ingot air iron_ingot air",
            "deepslate_lapis_ore deepslate_lapis_ore 1 3 air lapis_block air lapis_block deepslate lapis_block air lapis_block air",
            "deepslate_redstone_ore deepslate_redstone_ore 1 3 air redstone_block air redstone_block deepslate redstone_block air redstone_block air",
            "diamond_horse_armor diamond_horse_armor 1 3 diamond air diamond diamond diamond diamond diamond air diamond",
            "diamond_ore diamond_ore 1 3 air diamond air diamond stone diamond air diamond air",
            "emerald_ore emerald_ore 1 3 air emerald air emerald stone emerald air emerald air",
            "glow_berries glow_berries 1 2 sweet_berries glow_ink_sac",
            "gold_ore gold_ore 1 3 air gold_ingot air gold_ingot stone gold_ingot air gold_ingot air",
            "golden_horse_armor golden_horse_armor 1 3 gold_ingot air gold_ingot gold_ingot gold_ingot gold_ingot gold_ingot air gold_ingot",
            "iron_horse_armor iron_horse_armor 1 3 iron_ingot air iron_ingot iron_ingot iron_ingot iron_ingot iron_ingot air iron_ingot",
            "iron_ore iron_ore 1 3 air iron_ingot air iron_ingot stone iron_ingot air iron_ingot air",
            "lapis_ore lapis_ore 1 3 air lapis_block air lapis_block stone lapis_block air lapis_block air",
            "nether_gold_ore nether_gold_ore 1 3 air gold_ingot air gold_ingot netherrack gold_ingot air gold_ingot air",
            "nether_quartz_ore nether_quartz_ore 1 3 air quartz air quartz netherrack quartz air quartz air",
            "netherite_upgrade_smithing_template_from_netherite netherite_upgrade_smithing_template 1 3 diamond netherite_ingot diamond diamond netherrack diamond diamond diamond diamond",
            "redstone_ore redstone_ore 1 3 air redstone_block air redstone_block stone redstone_block air redstone_block air",
            "tuff_from_blasting_andesite tuff 1 0 andesite"};
        check(fixtures.length==26,"recipe count");
        for(String spec:fixtures){
            var row=spec.split(" ");
            int width=Integer.parseInt(row[3]);
            List<ItemStack> grid=Arrays.stream(row).skip(4).map(v->v.equals("air")?ItemStack.EMPTY:item(v).getDefaultInstance()).toList();
            net.minecraft.world.item.crafting.RecipeInput input=width==0?new net.minecraft.world.item.crafting.SingleRecipeInput(grid.getFirst()):net.minecraft.world.item.crafting.CraftingInput.of(width,grid.size()/width,grid);
            net.minecraft.world.item.crafting.Recipe recipe=s.getRecipeManager().byKey(ResourceKey.create(Registries.RECIPE,ResourceLocation.parse(row[0].contains(":")?row[0]:"skyblock:"+row[0]))).orElseThrow().value();
            check(recipe.matches(input,w),"recipe match "+spec);
            var result=recipe.assemble(input,w.registryAccess());
            check(result.is(item(row[1]))&&result.getCount()==Integer.parseInt(row[2]),"recipe output "+spec);
        }
    }
    static void rewards()throws Exception{
        String[] fixtures={"all_banner_patterns sentry_armor_trim_smithing_template",
            "all_light_sources eye_armor_trim_smithing_template",
            "all_purpur_blocks_levitated spire_armor_trim_smithing_template",
            "find_woodland_mansion vex_armor_trim_smithing_template",
            "kill_wither_in_fortress rib_armor_trim_smithing_template",
            "play_every_music_disc silence_armor_trim_smithing_template",
            "recreate_desert_pyramid dune_armor_trim_smithing_template",
            "sail_30km coast_armor_trim_smithing_template",
            "spyglass_at_all_animals wild_armor_trim_smithing_template",
            "war_pigs snout_armor_trim_smithing_template",
            "warden_hit_with_resistance ward_armor_trim_smithing_template"};
        check(fixtures.length==11,"reward count");
        for(String spec:fixtures){
            var row=spec.split(" ");var reward=item(row[1]);
            var src=pl.createCommandSourceStack().withPermission(4);
            int count=pl.getInventory().countItem(reward);
            s.getCommands().performPrefixedCommand(src,"advancement grant @s only skyblock:challenges/"+row[0]);
            check(pl.getInventory().countItem(reward)==count+1,"reward "+row[0]);
        }
    }
    static void plants()throws Exception{
        var q=p.offset(20,25,20);
        for(var a:BlockPos.betweenClosed(q.offset(-4,-1,-4),q.offset(4,-1,4)))w.setBlock(a,Blocks.DIRT.defaultBlockState(),2);
        for(var plant:List.of(Blocks.TALL_GRASS,Blocks.LARGE_FERN)){
            var e=EntityType.ENDERMAN.create(w,COMMAND);e.setPos(Vec3.atBottomCenterOf(q));
            e.setCarriedBlock(plant.defaultBlockState());
            var sel=(net.minecraft.world.entity.ai.goal.GoalSelector)field(Mob.class,"field_6201").get(e);
            var goals=sel.getAvailableGoals().stream().map(g->g.getGoal()).toList();
            var place=goals.stream().filter(g->g.getClass().getName().endsWith("$class_1561")).findFirst();
            for(int i=0;i<150&&e.getCarriedBlock()!=null;i++){
                if(place.isPresent())place.get().tick();else throw new AssertionError("missing enderman place goal "+goals);
            }
            check(e.getCarriedBlock()==null,"did not place "+plant);
            var first=BlockPos.betweenClosedStream(q.offset(-3,0,-3),q.offset(3,0,3)).filter(a->w.getBlockState(a).is(plant)).findFirst().orElseThrow().immutable();
            check(w.getBlockState(first.above()).is(plant),"top missing");
            var take=goals.stream().filter(g->g.getClass().getName().endsWith("$class_1563")).findFirst().orElseThrow();
            for(int i=0;i<2000&&e.getCarriedBlock()==null;i++)take.tick();
            check(e.getCarriedBlock()!=null&&e.getCarriedBlock().is(plant)&&e.getCarriedBlock().getValue(BlockStateProperties.DOUBLE_BLOCK_HALF)==DoubleBlockHalf.LOWER,"pickup");
        }
    }
    static void traderType()throws Exception{
        var q=p.above(120);
        for(var pos:BlockPos.betweenClosed(q.offset(-52,-1,-52),q.offset(52,-1,52)))w.setBlock(pos,Blocks.STONE.defaultBlockState(),2);
        for(String biome:List.of("desert","plains")){
            for(int dx:new int[]{-28,28})for(int dz:new int[]{-28,28}){
                var src=s.createCommandSourceStack().withPosition(q.offset(dx,0,dz).getCenter());
                for(int k:new int[]{-4,4})s.getCommands().getDispatcher().execute("fillbiome ~-28 ~-3 ~-28 ~27 ~3 ~27 minecraft:"+biome,src.withPosition(src.getPosition().add(0,k,0)));
            }
            var t=TraderSpawnerHelper.spawnTrader(w,rng,q);
            check(t!=null,"no trader");
            if(biome.equals("desert")){
                check(t.getVehicle() instanceof net.minecraft.world.entity.animal.camel.Camel,"no desert camel");
                var mount=t.getVehicle();check(!pl.startRiding(mount),"camel accepts extra passenger");
                t.discard();check(mount.isRemoved(),"camel left after despawn");
            }
            else check(t.getVehicle()==null&&!w.getEntitiesOfClass(net.minecraft.world.entity.animal.horse.TraderLlama.class,new AABB(t.blockPosition()).inflate(8)).isEmpty(),"no llamas");
        }
    }
    static void blaze(){
        var n=s.getLevel(Level.NETHER);
        for(boolean named:List.of(false,true)){
            var b=EntityType.BLAZE.spawn(n,new BlockPos(128,80,32),COMMAND);
            if(named)b.setCustomName(net.minecraft.network.chat.Component.literal("Test"));
            var to=new net.minecraft.world.level.portal.TeleportTransition(w,p.above(12).getCenter(),Vec3.ZERO,0,0,net.minecraft.world.level.portal.TeleportTransition.DO_NOTHING);
            var result=b.teleport(to);check(result!=null&&result.getType()==(named?EntityType.BLAZE:EntityType.BREEZE),"blaze conversion");
        }
    }
    static void heart()throws Exception{
        var q=p.offset(-26,62,0);
        s.getCommands().getDispatcher().execute("fillbiome ~-8 ~-8 ~-8 ~8 ~8 ~8 minecraft:pale_garden",s.createCommandSourceStack().withPosition(q.getCenter()));
        for(var a:BlockPos.betweenClosed(q.offset(-4,-1,-4),q.offset(4,-1,4)))w.setBlock(a,Blocks.DIRT.defaultBlockState(),2);
        var state=Blocks.PALE_OAK_SAPLING.defaultBlockState().setValue(SaplingBlock.STAGE,1);
        for(int i=0;i<150;i++){
            for(var a:BlockPos.betweenClosed(q.offset(-7,0,-7),q.offset(7,16,7)))if(!w.getBlockState(a).isAir())w.setBlock(a,Blocks.AIR.defaultBlockState(),2);
            w.setBlock(q.west(2),Blocks.OPEN_EYEBLOSSOM.defaultBlockState(),2);
            for(var a:BlockPos.betweenClosed(q,q.offset(1,0,1)))w.setBlock(a,state,2);
            ((SaplingBlock)Blocks.PALE_OAK_SAPLING).advanceTree(w,q,state,rng);
            if(BlockPos.betweenClosedStream(q.offset(-1,0,-1),q.offset(1,4,1)).anyMatch(a->w.getBlockState(a).is(Blocks.CREAKING_HEART)))return;
        }
        throw new AssertionError("heart");
    }
    static void trial()throws Exception{
        var start=find(w,BuiltinStructures.TRIAL_CHAMBERS,p);
        var pc=start.getPieces().stream().filter(a->pieceId(a).startsWith("trial_chambers/corridor/entrance")).findFirst().orElseThrow();
        var b=pc.getBoundingBox();int vault=0;BlockPos at=null;
        for(var a:BlockPos.betweenClosed(b.minX(),b.minY(),b.minZ(),b.maxX(),b.maxY(),b.maxZ())){
            if(w.getBlockState(a).is(Blocks.VAULT))vault++;
            if(w.getBlockState(a).is(Blocks.TRIAL_SPAWNER))at=a.immutable();
        }
        check(vault==2&&at!=null,"trial vaults "+vault+" spawner "+at);
        pl.setItemInHand(InteractionHand.MAIN_HAND,Items.BREEZE_ROD.getDefaultInstance());
        var hit=new BlockHitResult(at.getCenter(),Direction.UP,at,false);
        var result=net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.invoker().interact(pl,w,InteractionHand.MAIN_HAND,hit);
        check(result.consumesAction()&&w.getBlockEntity(at).saveWithoutMetadata(w.registryAccess()).toString().contains("breeze"),"activate trial spawner");
    }

    static void egg()throws Exception{
        var q=p.offset(-20,13,12);
        w.setBlock(q.below(),Blocks.SAND.defaultBlockState(),2);
        w.setBlock(q,Blocks.TURTLE_EGG.defaultBlockState(),2);
        var d=EntityType.DROWNED.create(w,COMMAND);d.setPos(q.above().getCenter());
        d.setItemInHand(InteractionHand.OFF_HAND,Items.SNIFFER_EGG.getDefaultInstance());
        var goal=new net.minecraft.world.entity.ai.goal.RemoveBlockGoal(Blocks.TURTLE_EGG,d,1.0,3);
        field(net.minecraft.world.entity.ai.goal.MoveToBlockGoal.class,"field_6512").set(goal,q);
        field(goal.getClass(),"field_6588").setInt(goal,65);
        goal.tick();
        check(w.getBlockState(q).is(Blocks.SNIFFER_EGG)&&w.getBlockState(q.above()).isAir()&&d.getOffhandItem().isEmpty(),"egg replacement "+w.getBlockState(q));
    }
    static void swift()throws Exception{
        var q=p.offset(-18,38,15);
        var menu=new net.minecraft.world.inventory.EnchantmentMenu(1,pl.getInventory(),net.minecraft.world.inventory.ContainerLevelAccess.create(w,q));
        var seed=(net.minecraft.world.inventory.DataSlot)field(menu.getClass(),"field_7814").get(menu);
        var ward=EntityType.WARDEN.spawn(w,q.east(2),COMMAND);
        for(int dist:new int[]{9,2}){
            ward.setPos(q.east(dist).getCenter());
            boolean found=false;
            for(int i=0;i<1024&&!found;i++){
                seed.set(i*31);
                var input=Items.DIAMOND_LEGGINGS.getDefaultInstance();
                var list=(List<?>)call(menu.getClass(),menu,"method_7637",w.registryAccess(),input,2,30);
                for(var ench:list)if(((net.minecraft.world.item.enchantment.EnchantmentInstance)ench).enchantment.is(net.minecraft.world.item.enchantment.Enchantments.SWIFT_SNEAK))found=true;
                check(!input.has(com.jsorrell.carpetskyadditions.SkyAdditionsDataComponents.SWIFT_SNEAK_ENCHANTABLE_COMPONENT),"temporary tag leaked");
            }
            check(found==(dist==2),"warden distance "+dist);
        }
    }

    static void dispense()throws Exception{
        var q=p.west(7);
        for(String value:List.of("true","no_splash","false")){
            rule("renewableDeepslate",value);
            w.setBlock(q.east(),Blocks.STONE.defaultBlockState(),2);
            w.setBlock(q,Blocks.DISPENSER.defaultBlockState().setValue(DispenserBlock.FACING,Direction.EAST),2);
            var inv=(net.minecraft.world.level.block.entity.DispenserBlockEntity)w.getBlockEntity(q);
            inv.setItem(0,PotionContents.createItemStack(Items.POTION,Potions.THICK));
            w.getBlockState(q).tick(w,q,rng);
            check(w.getBlockState(q.east()).is(value.equals("false")?Blocks.STONE:Blocks.DEEPSLATE),"dispenser "+value);
            if(!value.equals("false"))check(inv.getItem(0).is(Items.GLASS_BOTTLE),"empty bottle");
            inv.clearContent();
        }
        rule("renewableDeepslate","true");
    }
    static void bolt(){
        var q=p.offset(-8,23,2);
        w.setBlock(q,Blocks.GLOWSTONE.defaultBlockState(),2);
        w.setBlock(q.above(),Blocks.LIGHTNING_ROD.defaultBlockState().setValue(LightningRodBlock.FACING,Direction.UP),2);
        w.setBlock(q.east(),Blocks.VINE.defaultBlockState().setValue(VineBlock.WEST,true),2);
        var bolt=EntityType.LIGHTNING_BOLT.create(w,COMMAND);
        bolt.setPos(Vec3.atBottomCenterOf(q.above(2)));
        bolt.tick();check(w.getBlockState(q.east()).is(Blocks.GLOW_LICHEN),"rod to glowstone");
    }
}
