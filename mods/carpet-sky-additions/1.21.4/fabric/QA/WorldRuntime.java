package qa;

import com.jsorrell.carpetskyadditions.settings.SkyAdditionsSettings;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.levelgen.structure.*;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraft.world.phys.BlockHitResult;
import static qa.Mechanisms.*;

/** Fresh, disposable skyblock world. Read generated blocks without placing any structure templates. */
public final class WorldRuntime {
    private static final List<String> failures=new ArrayList<>();
    private static void out(String text){System.out.println("CSA_WORLD "+text);}
    private static void probe(String name,Work work){
        long t=System.nanoTime();
        try { work.run(); out("PASS "+name+" "+((System.nanoTime()-t)/1_000_000)+"ms"); }
        catch(Throwable ex){failures.add(name);out("FAIL "+name+" "+ex);ex.printStackTrace();}
    }
    private static Iterable<BlockPos> blocks(BoundingBox b){
        return BlockPos.betweenClosed(b.minX(),b.minY(),b.minZ(),b.maxX(),b.maxY(),b.maxZ());
    }
    public static void run(MinecraftServer server,ServerPlayer player,BlockPos pos)throws Exception {
        s=server; pl=player; w=s.overworld(); p=pos;
        var n=s.getLevel(Level.NETHER);
        var e=s.getLevel(Level.END);
        out("seed="+w.getSeed()+" start="+p);
        probe("End first exit podium and active return portal",()->podium(e));
        probe("Stronghold natural frames, actual silverfish spawner and eyes activate 3x3 portal",WorldRuntime::stronghold);
        probe("Ancient city enabled and disabled at distinct structure starts",WorldRuntime::city);
        probe("Bastion treasure without then with magma cube spawner",()->treasure(n));
        probe("End gateway enabled in naturally generated highlands",()->{
            check(!SkyAdditionsSettings.generateRandomEndGateways,"wrong default gateway");
            gateway();
        });
        probe("Witch hut monster pool",()->pool(w,BuiltinStructures.SWAMP_HUT,EntityType.WITCH));
        probe("Ocean monument monster pool",()->pool(w,BuiltinStructures.OCEAN_MONUMENT,EntityType.GUARDIAN));
        probe("Nether fortress monster pool",()->pool(n,BuiltinStructures.FORTRESS,EntityType.BLAZE,EntityType.WITHER_SKELETON));
        probe("Nether wastes portal",()->portal(n,Biomes.NETHER_WASTES,Blocks.NETHERRACK));
        probe("Crimson forest portal",()->portal(n,Biomes.CRIMSON_FOREST,Blocks.CRIMSON_NYLIUM));
        probe("Warped forest portal",()->portal(n,Biomes.WARPED_FOREST,Blocks.WARPED_NYLIUM));
        check(failures.isEmpty(),"world tests failed "+failures);
    }
    static void podium(ServerLevel e)throws Exception{
        var fight=e.getDragonFight();
        var loc=field(fight.getClass(),"field_13117");
        check(loc.get(fight)==null,"end should be fresh");
        call(fight.getClass(),fight,"method_12518",false);
        var q=(BlockPos)loc.get(fight);
        check(q!=null&&q.getY()>20&&q.getY()<120&&q.getX()==0&&q.getZ()==0,"uncorrected exit "+q);
        check(e.getBlockState(q).is(Blocks.BEDROCK)&&e.getBlockState(q.east()).isAir(),"inactive podium");
        call(fight.getClass(),fight,"method_12518",true);
        long count=BlockPos.betweenClosedStream(q.offset(-4,0,-4),q.offset(4,0,4)).filter(a->e.getBlockState(a).is(Blocks.END_PORTAL)).count();
        out("exit="+q+" portal blocks="+count);
        check(q.equals(loc.get(fight))&&count==20,"active portal count "+count);
    }
    static void stronghold() {
        var start=find(w,BuiltinStructures.STRONGHOLD,p);
        var b=start.getPieces().stream().filter(pc->pc.getType()==StructurePieceType.STRONGHOLD_PORTAL_ROOM).findFirst().orElseThrow().getBoundingBox();
        int frames=0,eyes=0,silver=0,active=0;
        var hand=InteractionHand.MAIN_HAND;
        var prev=pl.getItemInHand(hand);
        try{
            pl.setItemInHand(hand,new ItemStack(Items.ENDER_EYE,16));
            for(var q:blocks(b)){
                var state=w.getBlockState(q);
                if(state.is(Blocks.SPAWNER)&&w.getBlockEntity(q).saveWithoutMetadata(w.registryAccess()).toString().contains("minecraft:silverfish"))silver++;
                if(!state.is(Blocks.END_PORTAL_FRAME))continue;
                frames++;
                if(state.getValue(EndPortalFrameBlock.HAS_EYE))continue;
                var hit=new BlockHitResult(q.getCenter(),Direction.UP,q.immutable(),false);
                pl.getItemInHand(hand).useOn(new UseOnContext(pl,hand,hit));
                check(w.getBlockState(q).getValue(EndPortalFrameBlock.HAS_EYE),"eye placement "+q);
                eyes++;
            }
            for(var q:blocks(b))if(w.getBlockState(q).is(Blocks.END_PORTAL))active++;
            out("stronghold="+b.getCenter()+" frames="+frames+" filled="+eyes+" silverfish="+silver+" portal blocks="+active);
            check(frames==12&&silver==1&&active==9,"incomplete portal");
        }finally{pl.setItemInHand(hand,prev);}
    }
    static void city()throws Exception{
        check(SkyAdditionsSettings.generateAncientCityPortals,"city default");
        var seen=new HashSet<BlockPos>();
        try{
            for(boolean on:new boolean[]{true,false}){
                rule("generateAncientCityPortals",""+on);
                var start=find(w,BuiltinStructures.ANCIENT_CITY,on?p:p.offset(-20000,0,-20000));
                var b=start.getPieces().stream().filter(pc->pieceId(pc).startsWith("ancient_city/city_center/city_center")).findFirst().orElseThrow().getBoundingBox();
                check(seen.add(b.getCenter()),"reused city");
                int frame=0,shriek=0;
                for(var q:blocks(b)){
                    var st=w.getBlockState(q);
                    if(st.is(Blocks.REINFORCED_DEEPSLATE))frame++;
                    if(st.is(Blocks.SCULK_SHRIEKER)){check(st.getValue(SculkShriekerBlock.CAN_SUMMON),"inactive shrieker");shriek++;}
                }
                out("city="+b.getCenter()+" enabled="+on+" frame="+frame+" shrieker="+shriek);
                check(frame==(on?56:0)&&shriek==(on?1:0),"city block mismatch");
            }
        }finally{rule("generateAncientCityPortals","true");}
    }
    static void treasure(ServerLevel n)throws Exception{
        check(!SkyAdditionsSettings.generateMagmaCubeSpawners,"bastion default");
        try{
            for(boolean on:new boolean[]{false,true}){
                rule("generateMagmaCubeSpawners",""+on);
                BoundingBox b=null;
                for(int j=1;j<=42&&b==null;j++){
                    var start=find(n,BuiltinStructures.BASTION_REMNANT,new BlockPos(j*(on?1800:-1800),65,900));
                    for(var pc:start.getPieces())if(pieceId(pc).equals("bastion/treasure/bases/lava_basin")){b=pc.getBoundingBox();break;}
                }
                check(b!=null,"no treasure basin");
                int count=0;
                for(var q:blocks(b))if(n.getBlockState(q).is(Blocks.SPAWNER)){
                    check(n.getBlockEntity(q).saveWithoutMetadata(n.registryAccess()).toString().contains("minecraft:magma_cube"),"wrong spawner");count++;
                }
                out("treasure="+b.getCenter()+" enabled="+on+" magma cube spawner="+count);
                check(count==(on?1:0),"unexpected magma spawner");
            }
        }finally{rule("generateMagmaCubeSpawners","false");}
    }
    static void pool(ServerLevel l,ResourceKey<Structure> id,EntityType<?>... required){
        var start=find(l,id,p);
        var q=start.getPieces().getFirst().getBoundingBox().getCenter();
        l.getChunkAt(q);
        check(l.structureManager().getStructureAt(q,start.getStructure()).isValid(),"lost structure boundary "+id);
        var entries=l.getChunkSource().getGenerator().getMobsAt(l.getBiome(q),l.structureManager(),MobCategory.MONSTER,q).unwrap();
        out(id.location()+" "+q+" "+entries);
        for(var t:required)check(entries.stream().anyMatch(entry->entry.type==t),"missing spawn "+t);
        if(id==BuiltinStructures.SWAMP_HUT||id==BuiltinStructures.OCEAN_MONUMENT)check(entries.size()==1,"not restricted to structure pool");
    }
    static void portal(ServerLevel n,ResourceKey<Biome> biome,Block target){
        var gen=n.getChunkSource().getGenerator().getBiomeSource();
        var sampler=n.getChunkSource().randomState().sampler();
        for(int i=0;i<4096;i++){
            var q=new BlockPos(7200+(i%64)*80,74,7200+(i/64)*80);
            if(!gen.getNoiseBiome(q.getX()>>2,18,q.getZ()>>2,sampler).is(biome))continue;
            if(!BlockPos.betweenClosedStream(q.offset(-2,-1,-2),q.offset(2,-1,2)).allMatch(a->n.getBiome(a).is(biome)))continue;
            var r=n.getPortalForcer().createPortal(q,Direction.Axis.X).orElseThrow();
            long count=BlockPos.betweenClosedStream(r.minCorner.offset(-5,-2,-5),r.minCorner.offset(5,2,5)).filter(a->n.getBlockState(a).is(target)).count();
            out("portal "+biome.location()+" "+r.minCorner+" "+target+"="+count);
            check(count==8,"wrong portal material");return;
        }
        throw new AssertionError("no contiguous "+biome.location());
    }
}
