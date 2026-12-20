package qa;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderSet;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.ElderGuardian;
import net.minecraft.world.entity.monster.piglin.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.enchantment.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.*;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import static net.minecraft.world.entity.EntitySpawnReason.COMMAND;
import static net.minecraft.world.entity.MobCategory.MONSTER;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

// Run only on the integrated server thread in the QA sandbox. No changes to the shipped JAR.
public final class MobRuntime {
    private final MinecraftServer server;
    private final ServerLevel world;
    private final ServerPlayer player;
    private final BlockPos arena;
    private final List<String> errors = new ArrayList<>();
    private MobRuntime(MinecraftServer s,ServerPlayer p,BlockPos pos){
        server=s; world=s.overworld(); player=p; arena=pos.atY(284);
    }
    @FunctionalInterface interface Action {void run() throws Exception;}
    static void log(String message){System.out.println("CSA_MOB "+message);}
    static void check(boolean condition,String message){if(!condition)throw new AssertionError(message);}
    private void test(String name,Action action) {
        try {action.run();log("PASS "+name);}
        catch(Throwable ex){errors.add(name);log("FAIL "+name+" "+ex);ex.printStackTrace();}
    }
    public static void prepare(MinecraftServer s){
        var probe=new MobRuntime(s,s.getPlayerList().getPlayers().getFirst(),s.overworld().getSharedSpawnPos());
        var targets=new LinkedHashMap<BlockPos,ServerLevel>();
        for(var key:List.of(BuiltinStructures.STRONGHOLD,BuiltinStructures.ANCIENT_CITY,BuiltinStructures.BASTION_REMNANT)){
            var w=key==BuiltinStructures.BASTION_REMNANT?s.getLevel(Level.NETHER):s.overworld();
            var at=probe.structure(w,key);
            w.setChunkForced(at.getX()>>4,at.getZ()>>4,true);
            targets.put(at,w);
        }
        int start=s.getTickCount();
        Probe.ready=()->{
            int elapsed=s.getTickCount()-start;
            check(elapsed<300,"forced chunks timeout");
            if(elapsed<5||targets.entrySet().stream().anyMatch(e->!e.getValue().isPositionEntityTicking(e.getKey())))return false;
            log("remote structure chunks are entity ticking after "+elapsed+" ticks");
            return true;
        };
    }
    public static void run(MinecraftServer s,ServerPlayer player,BlockPos pos) throws Exception {
        var probe=new MobRuntime(s,player,pos);
        var held=player.getMainHandItem().copy();
        try {
            player.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
            probe.test("lightning -> elder guardian -> wet sponge (off/on)",probe::sponge);
            probe.test("actual kill drops: jockey both kill orders, zoglin, enderman plants",probe::kills);
            probe.test("buffed endermite and piglin brute death drops",probe::rareLoot);
            probe.test("piglin gold intake and item throws (19/19)",probe::barter);
            probe.test("stronghold skeleton kill -> otherside",()->probe.disc(probe.world,BuiltinStructures.STRONGHOLD,Items.MUSIC_DISC_OTHERSIDE));
            probe.test("ancient city skeleton kill -> disc fragment 5",()->probe.disc(probe.world,BuiltinStructures.ANCIENT_CITY,Items.DISC_FRAGMENT_5));
            probe.test("bastion skeleton kill -> Pigstep",()->probe.disc(s.getLevel(Level.NETHER),BuiltinStructures.BASTION_REMNANT,Items.MUSIC_DISC_PIGSTEP));
            probe.test("bastion spawn table (off/on) and natural spawn attempts",probe::bastion);
        } finally {player.setItemInHand(MAIN_HAND,held);}
        check(probe.errors.isEmpty(),"mob tests failed "+probe.errors);
        log("PASS all 8 groups");
    }
    void carpet(String rule,boolean value)throws Exception {
        server.getCommands().getDispatcher().execute("carpet "+rule+" "+value,server.createCommandSourceStack());
    }
    static List<ItemEntity> items(ServerLevel w,BlockPos q){
        return w.getEntitiesOfClass(ItemEntity.class,new AABB(q).inflate(3));
    }
    static int collect(ServerLevel w,BlockPos q,Item item){
        int n=0;
        for(var e:items(w,q)) {
            if(e.getItem().is(item))n+=e.getItem().getCount();
            e.discard();
        }
        return n;
    }
    void kill(LivingEntity mob){
        check(mob.hurtServer(world,world.damageSources().playerAttack(player),1000f)&&mob.isDeadOrDying(),"failed to kill "+mob);
        mob.discard();
    }
    void sponge()throws Exception {
        check(carpet.CarpetSettings.renewableSponges,"expected default renewableSponges");
        try {
            for(boolean enabled:new boolean[]{false,true}) {
                carpet("renewableSponges",enabled);
                var q=enabled?arena:arena.east(12);
                world.getChunkAt(q);
                var g=EntityType.GUARDIAN.spawn(world,q,COMMAND);
                var bolt=EntityType.LIGHTNING_BOLT.create(world,COMMAND);
                bolt.setPos(Vec3.atBottomCenterOf(q));world.addFreshEntity(bolt);bolt.tick();bolt.discard();
                var elders=world.getEntitiesOfClass(ElderGuardian.class,new AABB(q).inflate(4));
                check(g.isRemoved()==enabled&&elders.size()==(enabled?1:0),"lightning enabled="+enabled+", elder count="+elders.size());
                if(enabled) {
                    kill(elders.getFirst());
                    check(collect(world,q,Items.WET_SPONGE)==1,"missing wet sponge from actual kill");
                } else {check(g.getHealth()<g.getMaxHealth(),"control guardian not struck");g.discard();}
            }
        } finally {carpet("renewableSponges",true);}
    }
    void kills(){
        var q=arena.west(12);world.getChunkAt(q);
        for(boolean spiderFirst:new boolean[]{true,false}){
            var spider=EntityType.SPIDER.create(world,COMMAND);
            var skeleton=EntityType.SKELETON.create(world,COMMAND);
            spider.setPos(q.getCenter());skeleton.setPos(q.getCenter());
            world.addFreshEntity(spider);world.addFreshEntity(skeleton);
            check(skeleton.startRiding(spider,true),"jockey mount");
            var first=spiderFirst?(LivingEntity)spider:skeleton;
            var second=spiderFirst?(LivingEntity)skeleton:spider;
            check(first.hurtServer(world,world.damageSources().playerAttack(player),1000f)&&first.isDeadOrDying(),"first jockey kill");
            check(collect(world,q,Items.COBWEB)==1,"missing first cobweb spiderFirst="+spiderFirst);
            kill(second);
            check(collect(world,q,Items.COBWEB)==0,"duplicate cobweb");
            first.discard();
        }
        kill(EntityType.ZOGLIN.spawn(world,q,COMMAND));
        check(collect(world,q,Items.PIGLIN_BANNER_PATTERN)==1,"piglin banner pattern");
        for(var b:List.of(Blocks.TALL_GRASS,Blocks.LARGE_FERN)){
            var e=EntityType.ENDERMAN.spawn(world,q,COMMAND);
            e.setCarriedBlock(b.defaultBlockState());kill(e);
            check(collect(world,q,b.asItem())==1,"carried plant "+b);
        }
    }
    void rareLoot(){
        var q=arena.north(14);world.getChunkAt(q);
        for(int mask=0;mask<4;mask++) {
            int drops=0,kills=0;
            while(kills<(mask==3?300:24)&&drops==0) {
                var mite=EntityType.ENDERMITE.spawn(world,q,COMMAND);
                if((mask&1)!=0)mite.addEffect(new MobEffectInstance(MobEffects.LEVITATION,100));
                if((mask&2)!=0)mite.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING,100));
                kill(mite);kills++;drops+=collect(world,q,Items.ELYTRA);
            }
            check(drops==(mask==3?1:0),"elytra mask="+mask+" drops="+drops);
            log("endermite effect mask="+mask+" kills="+kills+" elytra="+drops);
        }
        for(int i=1;i<=600;i++) {
            kill(EntityType.PIGLIN_BRUTE.spawn(world,q,COMMAND));
            if(collect(world,q,Items.ANCIENT_DEBRIS)>0){log("first ancient debris on brute death "+i);return;}
        }
        throw new AssertionError("no ancient debris after 600 kills");
    }
    void barter()throws Exception {
        var q=arena.south(14);world.getChunkAt(q);
        var pig=EntityType.PIGLIN.spawn(world,q,COMMAND);pig.setBaby(false);
        var finish=PiglinAi.class.getDeclaredMethod("method_24741",ServerLevel.class,Piglin.class,boolean.class);
        finish.setAccessible(true);
        var soul=world.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SOUL_SPEED);
        Map<String, int[]> expected=new HashMap<>();
        for(String spec:("enchanted_book:1:1 iron_boots:1:1 fire_resistance:1:1 splash_fire_resistance:1:1 water:1:1 "+
                "iron_nugget:10:36 ender_pearl:2:4 string:3:9 quartz:5:12 obsidian:1:1 crying_obsidian:1:3 fire_charge:1:1 "+
                "leather:2:4 soul_sand:2:8 nether_brick:2:8 spectral_arrow:6:12 gravel:8:16 blackstone:8:16 gilded_blackstone:1:3").split(" ")){
            String[] parts=spec.split(":");expected.put(parts[0],new int[]{Integer.parseInt(parts[1]),Integer.parseInt(parts[2])});
        }
        var counts=new TreeMap<String,Integer>();
        try {
            for(int i=0;i<1800&&counts.size()<expected.size();i++){
                player.setItemInHand(MAIN_HAND,new ItemStack(Items.GOLD_INGOT));
                check(pig.interact(player,MAIN_HAND).consumesAction()&&pig.getOffhandItem().is(Items.GOLD_INGOT),"piglin did not accept gold at "+i);
                check(player.getAbilities().instabuild||player.getMainHandItem().isEmpty(),"gold not consumed");
                // Skip the admiration timer only. Vanilla code consumes the ingot and throws its own reward.
                pig.getBrain().eraseMemory(MemoryModuleType.ADMIRING_ITEM);
                finish.invoke(null,world,pig,true);
                var drops=items(world,q);
                check(drops.size()==1&&pig.getOffhandItem().isEmpty(),"barter drops="+drops.size()+" at "+i);
                var stack=drops.getFirst().getItem();
                String id=BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
                if(stack.is(Items.POTION)||stack.is(Items.SPLASH_POTION)){
                    var contents=stack.get(DataComponents.POTION_CONTENTS);
                    id=(stack.is(Items.SPLASH_POTION)?"splash_":"")+(contents.is(Potions.WATER)?"water":contents.is(Potions.FIRE_RESISTANCE)?"fire_resistance":"unexpected");
                }
                if(stack.is(Items.ENCHANTED_BOOK)||stack.is(Items.IRON_BOOTS))
                    check(EnchantmentHelper.getEnchantmentsForCrafting(stack).getLevel(soul)>0,"missing Soul Speed");
                var bounds=expected.get(id);
                check(bounds!=null&&stack.getCount()>=bounds[0]&&stack.getCount()<=bounds[1],"unexpected barter "+stack+" id="+id);
                counts.merge(id,1,Integer::sum);
                drops.getFirst().discard();
            }
            log("barter results "+counts);
            check(counts.keySet().equals(expected.keySet()),"missing outcomes in 1800 trades");
        } finally {pig.discard();player.setItemInHand(MAIN_HAND,ItemStack.EMPTY);}
    }
    BlockPos structure(ServerLevel w,ResourceKey<Structure> key){
        var structure=w.registryAccess().lookupOrThrow(Registries.STRUCTURE).getOrThrow(key);
        var at=w.getChunkSource().getGenerator().findNearestMapStructure(w,HolderSet.direct(structure),arena,120,false);
        check(at!=null,"locate "+key);
        var start=w.getChunkAt(at.getFirst()).getStartForStructure(structure.value());
        if(start==null)start=w.structureManager().getStructureAt(at.getFirst(),structure.value());
        check(start!=null&&start.isValid(),"structure start "+key);
        var box=start.getPieces().stream().map(StructurePiece::getBoundingBox).max(Comparator.comparingInt(b->b.getXSpan()*b.getZSpan())).orElseThrow();
        var q=box.getCenter();w.getChunkAt(q);
        check(w.structureManager().getStructureWithPieceAt(q,structure.value()).isValid(),"missing structure piece "+key);
        return q;
    }
    void disc(ServerLevel w,ResourceKey<Structure> key,Item target){
        var q=structure(w,key);
        var orig=player.position();var level=player.serverLevel();
        check(player.teleportTo(w,q.getX()+0.5,q.getY()+5,q.getZ()+0.5,Set.of(),0,0,false),"transfer");
        check(w.isPositionEntityTicking(q),"inactive chunk");
        var shooter=EntityType.SKELETON.spawn(w,q,COMMAND);
        var arrow=EntityType.ARROW.create(w,COMMAND);arrow.setOwner(shooter);arrow.setPos(q.getCenter());
        try{
            for(int i=1;i<=500;i++) {
                var c=EntityType.CREEPER.spawn(w,q,COMMAND);
                check(c.hurtServer(w,w.damageSources().arrow(arrow,shooter),1000f)&&c.isDeadOrDying(),"creeper death");
                if(i<3)log("kill at "+c.position()+" ticking="+w.isPositionEntityTicking(q)+" entities="+items(w,q).stream().map(e->e.getItem().toString()).toList());
                c.discard();
                if(collect(w,q,target)>0){log(target+" at "+q+" on skeleton-arrow kill "+i);return;}
            }
            throw new AssertionError("no "+target+" at "+q);
        }finally{shooter.discard();arrow.discard();w.setChunkForced(q.getX()>>4,q.getZ()>>4,false);player.teleportTo(level,orig.x,orig.y,orig.z,Set.of(),0,0,false);}
    }
    void bastion()throws Exception {
        var n=server.getLevel(Level.NETHER);
        var q=structure(n,BuiltinStructures.BASTION_REMNANT);
        check(carpet.CarpetSettings.piglinsSpawningInBastions,"missing default piglinsSpawningInBastions");
        var gen=n.getChunkSource().getGenerator();
        try{
            for(boolean enabled:new boolean[]{false,true}) {
                carpet("piglinsSpawningInBastions",enabled);
                var entries=gen.getMobsAt(n.getBiome(q),n.structureManager(),MONSTER,q).unwrap();
                log("bastion at "+q+" enabled="+enabled+" spawn entries="+entries);
                check(entries.stream().anyMatch(d->d.type==EntityType.PIGLIN_BRUTE&&d.getWeight().asInt()==5&&d.minCount==1&&d.maxCount==2)==enabled,"brute spawn override");
                if(enabled)check(entries.size()==3&&entries.stream().anyMatch(d->d.type==EntityType.PIGLIN)&&entries.stream().anyMatch(d->d.type==EntityType.HOGLIN),"piglin/hoglin spawn override");
            }
        }finally{carpet("piglinsSpawningInBastions",true);}
        var origin=player.position();var level=player.serverLevel();var yaw=player.getYRot();var pitch=player.getXRot();
        for(var p:BlockPos.betweenClosed(q.offset(-8,-1,-8),q.offset(8,-1,8)))n.setBlock(p,Blocks.BLACKSTONE.defaultBlockState(),2);
        try{
            check(player.teleportTo(n,q.getX()+0.5,q.getY()+36,q.getZ()+0.5,Set.of(),0,0,false),"nether transfer");
            int rounds=0;
            for(int i=1;i<=180;i++){
                NaturalSpawner.spawnCategoryForPosition(MONSTER,n,q);
                var mobs=n.getEntitiesOfClass(Mob.class,new AABB(q).inflate(14));
                boolean brute=mobs.stream().anyMatch(e->e.getType()==EntityType.PIGLIN_BRUTE);
                mobs.forEach(Entity::discard);
                if(brute&&++rounds==2){log("bastion natural spawn algorithm produced brutes in 2 separate waves in "+i+" attempts");return;}
            }
            throw new AssertionError("brute waves="+rounds+" after 180 attempted spawn cycles");
        } finally {
            check(player.teleportTo(level,origin.x,origin.y,origin.z,Set.of(),yaw,pitch,false),"return from nether");
        }
    }
}
