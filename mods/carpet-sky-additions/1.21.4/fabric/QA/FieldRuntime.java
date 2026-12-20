package qa;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.Dolphin;
import net.minecraft.world.entity.animal.allay.Allay;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Vex;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.ComparatorBlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.*;
import net.minecraft.world.InteractionHand;
import com.jsorrell.carpetskyadditions.fakes.VexInterface;
import static net.minecraft.world.entity.EntitySpawnReason.COMMAND;

/** Let the integrated server advance the world and run its own physics, redstone and AI. */
public final class FieldRuntime {
    static ServerLevel w;
    static BlockPos p,rail,note,pool;
    static ServerPlayer pl;
    static Vex vex;
    static boolean sand,red,diamond,control,allay,heart;
    static int notes,fed;
    static List<Dolphin> pod=new ArrayList<>();
    static Set<String> errors=new LinkedHashSet<>();
    static void log(String msg){System.out.println("CSA_FIELD "+msg);}
    static void place(BlockPos q,Block b){w.setBlockAndUpdate(q,b.defaultBlockState());}
    static void inspect(boolean ok,String key){if(!ok)errors.add(key);}
    static void channel(BlockPos q,Block coral){
        for(int x=0;x<10;x++){
            place(q.east(x).north(),Blocks.STONE);place(q.east(x).south(),Blocks.STONE);
        }
        place(q.west(),Blocks.STONE);place(q.east(9),Blocks.STONE);
        w.setBlock(q,coral.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED,true),3);
        place(q.east(),Blocks.WATER);
        place(q.east(),Blocks.AIR);
        w.scheduleTick(q,net.minecraft.world.level.material.Fluids.WATER,1);
    }
    public static void prepare(MinecraftServer s)throws Exception{
        w=s.overworld();pl=s.getPlayerList().getPlayers().getFirst();p=w.getSharedSpawnPos().atY(130);
        rail=p.north(7);note=rail.west(3);pool=p.south(19).below(3);
        for(var a:BlockPos.betweenClosed(p.offset(-15,-1,-14),p.offset(15,-1,2)))place(a,Blocks.STONE);
        for(int dx:new int[]{-9,9}){
            var q=p.offset(dx,0,-8);
            var coal=new ItemEntity(w,q.getX()+.5,q.getY()+.1,q.getZ()+.5,new ItemStack(Items.COAL_BLOCK,dx<0?64:63));
            coal.setDeltaMovement(Vec3.ZERO);w.addFreshEntity(coal);place(q.above(9),Blocks.ANVIL);
        }
        channel(p.west(13),Blocks.DEAD_BRAIN_CORAL);
        channel(p.east(3),Blocks.DEAD_FIRE_CORAL_FAN);
        place(rail,Blocks.DETECTOR_RAIL);
        w.setBlock(rail.east(),Blocks.COMPARATOR.defaultBlockState().setValue(ComparatorBlock.FACING,Direction.WEST),3);
        var cart=EntityType.MINECART.spawn(w,rail,COMMAND);
        vex=EntityType.VEX.spawn(w,rail,COMMAND);vex.setNoAi(true);vex.setPersistenceRequired();
        inspect(vex.startRiding(cart,true),"mount");
        place(note,Blocks.NOTE_BLOCK);
        s.getCommands().getDispatcher().execute("fillbiome ~-14 ~-4 ~-14 ~13 ~5 ~13 minecraft:ocean",s.createCommandSourceStack().withPosition(pool.getCenter()));
        for(var a:BlockPos.betweenClosed(pool.offset(-12,-2,-12),pool.offset(12,2,12))){
            int x=a.getX()-pool.getX(),z=a.getZ()-pool.getZ(),y=a.getY()-pool.getY();
            if(y==-2||Math.abs(x)==12||Math.abs(z)==12)place(a,Blocks.STONE);
            else if(y==-1)place(a,Blocks.SAND);
            else if(y<=1)place(a,Blocks.WATER);
        }
        for(int i=0;i<12;i++){
            var d=EntityType.DOLPHIN.spawn(w,pool.offset(i%4*2-3,0,i/4*2-2),COMMAND);
            d.setPersistenceRequired();pod.add(d);
        }
        int start=s.getTickCount();
        s.getCommands().getDispatcher().execute("tick sprint 730",s.createCommandSourceStack());
        Probe.ready=()->{
            int tick=s.getTickCount()-start;
            if(tick<=0)return false;
            if(!heart){
                for(var d:pod){
                    if(d.getMainHandItem().is(Items.HEART_OF_THE_SEA)){log("heart in dolphin hand after feeds="+fed+" ticks="+tick);heart=true;break;}
                    if(!d.gotFish()&&d.isAlive()&&d.getAirSupply()>100&&tick%10==0){
                        pl.setItemInHand(InteractionHand.MAIN_HAND,Items.COD.getDefaultInstance());
                        d.interact(pl,InteractionHand.MAIN_HAND);
                        if(d.gotFish())fed++;
                    }
                }
            }
            if(tick<=200&&tick%40==0&&!vex.isRemoved()){
                var a=((VexInterface)vex).getAllayer();
                int value=w.getBlockState(rail).getAnalogOutputSignal(w,rail);
                int comparator=((ComparatorBlockEntity)w.getBlockEntity(rail.east())).getOutputSignal();
                log("note "+(notes+1)+" detector="+value+" comparator="+comparator+" expected="+a.getNextNote());
                inspect(value==a.getNextNote()&&comparator==value,"comparator");
                w.setBlock(note,Blocks.NOTE_BLOCK.defaultBlockState().setValue(NoteBlock.NOTE,comparator),3);
                place(note.west(),Blocks.REDSTONE_BLOCK);notes++;
            }
            if(tick%40==4)place(note.west(),Blocks.AIR);
            if(!allay&&vex.isRemoved()&&!w.getEntitiesOfClass(Allay.class,new AABB(rail).inflate(10)).isEmpty()){
                log("allay created by powered note blocks tick="+tick);allay=true;
            }
            if(tick==40){
                diamond=Mechanisms.dropped(w,p.offset(-9,0,-8),Items.DIAMOND)==1&&Mechanisms.dropped(w,p.offset(-9,0,-8),Items.COAL_BLOCK)==0;
                control=Mechanisms.dropped(w,p.offset(9,0,-8),Items.DIAMOND)==0&&Mechanisms.dropped(w,p.offset(9,0,-8),Items.COAL_BLOCK)==63;
                log("free falling anvils 64 -> diamond="+diamond+" 63 unchanged="+control);
            }
            if(tick>=315){
                if(!sand&&Mechanisms.dropped(w,p.west(13),Items.SAND)>0){log("sand drop tick="+tick);sand=true;}
                if(!red&&Mechanisms.dropped(w,p.east(3),Items.RED_SAND)>0){log("red sand drop tick="+tick);red=true;}
            }
            return tick>=730;
        };
    }
    public static void run(MinecraftServer s,ServerPlayer player,BlockPos pos){
        inspect(diamond&&control,"anvil");inspect(sand&&red,"sand");inspect(notes==5&&allay,"music");inspect(heart,"heart");
        log("SUMMARY 730 ticks, fish feeds="+fed+" failed="+errors);
        if(!errors.isEmpty())throw new AssertionError(errors);
    }
}
