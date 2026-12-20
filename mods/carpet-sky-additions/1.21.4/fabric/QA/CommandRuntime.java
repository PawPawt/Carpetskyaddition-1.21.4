package qa;
import carpet.CarpetSettings;
import com.jsorrell.carpetskyadditions.settings.SkyAdditionsSettings;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import java.nio.file.*;
import java.util.*;

public final class CommandRuntime {
    static CommandDispatcher<CommandSourceStack> d;
    static CommandSourceStack op;
    static void log(String msg){System.out.println("CSA_CMD "+msg);}
    static void check(boolean ok,String s){if(!ok)throw new AssertionError(s);}
    static int cmd(String c)throws Exception{
        int result=d.execute(c,op);
        log("/"+c+" result="+result);
        return result;
    }
    static boolean allow(String c, int permission)throws Exception{
        try{d.execute(c,op.withPermission(permission));return true;}
        catch(CommandSyntaxException e){return false;}
    }
    public static void run(MinecraftServer s,ServerPlayer pl,BlockPos pos)throws Exception {
        d=s.getCommands().getDispatcher();
        op=pl.createCommandSourceStack().withPermission(4);
        var root=s.getWorldPath(LevelResource.ROOT);
        check(!allow("carpet commontick ture",4),"mistyped rule accepted");
        cmd("carpet");cmd("carpet list");cmd("carpet commandTick");
        check(CarpetSettings.commandTick.equals("ops"),"initial commandTick");
        cmd("carpet commandTick true");
        check(CarpetSettings.commandTick.equals("true"),"commandTick");
        for(String option:List.of("true","false","ops")){
            cmd("carpet commandTick "+option);
            check(CarpetSettings.commandTick.equals(option),"commandTick value");
            for(int perm=0;perm<=4;perm++){
                boolean allowed=allow("tick query",perm);
                log("commandTick="+option+" level="+perm+" /tick query allowed="+allowed);
                check(allowed==(perm>=3),"tick permission difference");
            }
        }
        cmd("carpet setDefault commandTick true");
        check(Files.readAllLines(root.resolve("carpet.conf")).contains("commandTick true"),"persist");
        cmd("carpet removeDefault commandTick");
        check(!Files.readString(root.resolve("carpet.conf")).contains("commandTick")&&CarpetSettings.commandTick.equals("ops"),"remove");
        var clock=s.tickRateManager();
        for(int speed:new int[]{40,100,200,20}){cmd("tick rate "+speed);check(clock.tickrate()==speed,"speed");}
        cmd("tick freeze");check(clock.isFrozen(),"frozen");
        cmd("tick step 1");check(clock.frozenTicksToRun()==1,"step");
        cmd("tick step stop");
        cmd("tick step 20");check(clock.frozenTicksToRun()==20,"step20");
        cmd("tick unfreeze");check(!clock.isFrozen(),"resume");
        cmd("tick sprint 24000");check(clock.isSprinting(),"sprint started");
        cmd("tick sprint stop");check(!clock.isSprinting(),"sprint stopped");
        log("PASS tick controls and permission tests");
        for(String rule:List.of("commandPlayer","commandLog","commandSpawn","commandDistance","commandInfo","commandDraw","commandScript","commandProfile","commandPerimeterInfo","commandTrackAI")){
            var field=CarpetSettings.class.getDeclaredField(rule);String old=String.valueOf(field.get(null));
            cmd("carpet "+rule+" true");check("true".equals(field.get(null)),rule);cmd("carpet "+rule+" "+old);
            check(old.equals(field.get(null)),"restore "+rule);
        }
        log("PASS command flags");
        cmd("carpetskyadditions");cmd("carpetskyadditions list");
        cmd("carpetskyadditions setDefault lavaFromWanderingTrader true");
        var f=root.resolve("carpetskyadditions.conf");
        check(Files.readAllLines(f).contains("lavaFromWanderingTrader true")&&SkyAdditionsSettings.lavaFromWanderingTrader,"persist extension");
        cmd("carpetskyadditions removeDefault lavaFromWanderingTrader");
        check(!Files.readString(f).contains("lavaFromWanderingTrader")&&!SkyAdditionsSettings.lavaFromWanderingTrader,"remove extension");
        check(!allow("skyisland new",0),"OP only");
        int id=cmd("skyisland new"),id2=cmd("skyisland new");
        check(id==1&&id2==2,"IDs");cmd("skyisland locate "+id);
        check(cmd("skyisland join "+id)==1,"join self");
        var one=pl.getRespawnPosition();
        check(one!=null&&one.closerThan(pl.blockPosition(),5),"respawn 1");
        check(cmd("skyisland join "+id2+" "+pl.getScoreboardName())==1,"join name");
        var two=pl.getRespawnPosition();check(two!=null&&!two.equals(one)&&two.closerThan(pl.blockPosition(),5),"respawn 2");
        log("PASS islands and persistent rules: "+one+" / "+two);
        cmd("carpet commandPlayer true");
        String name="SkyQaBot";
        check(cmd("player "+name+" spawn")>0,"spawn accepted");
        long stop=System.nanoTime()+25_000_000_000L;
        s.managedBlock(()->s.getPlayerList().getPlayerByName(name)!=null||System.nanoTime()>stop);
        var bot=s.getPlayerList().getPlayerByName(name);
        check(bot!=null,"fake player did not join");
        check(cmd("skyisland join 1 "+name)==1&&one.equals(bot.getRespawnPosition())&&two.equals(pl.getRespawnPosition()),"two islands");
        for(String c:List.of("attack continuous","use continuous","jump continuous","sneak","stop","kill"))cmd("player "+name+" "+c);
        log("PASS fake player on separate island, action commands dispatched");
    }
}
