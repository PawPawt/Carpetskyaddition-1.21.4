package qa;
import com.jsorrell.carpetskyadditions.SkyAdditionsExtension;
import com.jsorrell.carpetskyadditions.SkyAdditionsDataComponents;
import com.jsorrell.carpetskyadditions.config.*;
import com.jsorrell.carpetskyadditions.gen.SkyBlockChunkGenerator;
import com.jsorrell.carpetskyadditions.settings.SkyAdditionsSettings;
import me.shedaniel.autoconfig.AutoConfig;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.*;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.components.Button;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.Items;
import java.util.*;
import java.util.stream.Stream;
import java.nio.file.*;

public final class Probe implements ClientModInitializer {
    private static final String mode = System.getProperty("qa.mode","oak");
    private static final String suite = System.getProperty("qa.suite","");
    private static final boolean normal=mode.equals("normal"), acacia=mode.equals("acacia");
    private static volatile int step=0;
    private static int delay=0;
    static java.util.function.BooleanSupplier ready;
    private static String last="";
    private static void msg(String s) {System.out.println("CSA_TEST " + s);}
    private static void require(boolean v,String s){if(!v)throw new AssertionError(s);}
    private static void fail(Throwable e) {step=100;msg("FAIL "+e);e.printStackTrace();Minecraft.getInstance().execute(()->Minecraft.getInstance().stop());}
    public void onInitializeClient(){
        if(!Files.isRegularFile(Path.of("QA_SANDBOX"))) throw new IllegalStateException("QA requires a disposable isolated directory");
        ClientTickEvents.END_CLIENT_TICK.register(mc->{try{client(mc);}catch(Throwable t){fail(t);}});
        ServerTickEvents.END_SERVER_TICK.register(s->{if(step==3 && s.getTickCount()>8 && s.getPlayerList().getPlayerCount()>0
                && (suite.isEmpty() || s.getPlayerList().getPlayers().getFirst().hasClientLoaded())){
            step=4;
            try{
                if(suite.equals("MobRuntime")||suite.equals("FieldRuntime")){
                    var prep=Class.forName("qa."+suite).getDeclaredMethod("prepare",MinecraftServer.class);
                    prep.invoke(null,s);
                }
                step=7;
            }catch(Throwable t){fail(t);}
        }
        if(step==7){
            try{
                if(ready!=null&&!ready.getAsBoolean())return;
                ready=null;step=4;verify(s);step=5;
            }catch(Throwable t){fail(t);}
        }});
    }
    private static void client(Minecraft mc)throws Exception{
        if(mc.getOverlay()!=null)return;
        String current=mc.screen==null?"none":mc.screen.getClass().getSimpleName()+" "+mc.screen.getTitle().getString();
        if(!current.equals(last)){msg("screen "+current);last=current;}
        if((step==3||step==7)&&mc.screen instanceof DemoIntroScreen){mc.screen.onClose();return;}
        if(step==0 && mc.screen instanceof TitleScreen){
            var holder=AutoConfig.getConfigHolder(SkyAdditionsConfig.class);
            var c=holder.get();
            c.defaultToSkyBlockWorld=!normal;
            c.enableDatapackByDefault=!normal;
            c.initialTreeType=acacia?"Acacia":"Oak";
            c.autoEnableDefaultSettings=true;
            holder.save();
            require(holder.load(),"Cloth read");
            require(holder.get().defaultToSkyBlockWorld==!normal && holder.get().enableDatapackByDefault==!normal
                    && holder.get().initialTreeType.equals(c.initialTreeType) && holder.get().autoEnableDefaultSettings,"Cloth config persistence");
            var config=new ModMenuIntegration().getModConfigScreenFactory().create(mc.screen);
            msg("Cloth config "+config.getClass().getName()+" "+config.getTitle().getString());
            step=1;mc.setScreen(config);
        }else if(step==1 && ++delay>5){
            step=2;CreateWorldScreen.openFresh(mc,new TitleScreen());
        }else if(step==2 && mc.screen instanceof CreateWorldScreen create){
            var ui=create.getUiState();
            if(!suite.isEmpty())ui.setSeed("123456789");
            msg("world type "+ui.getWorldType().describePreset().getString()+" packs "+ui.getSettings().dataConfiguration().dataPacks().getEnabled());
            require((ui.getSettings().selectedDimensions().overworld() instanceof SkyBlockChunkGenerator)!=normal,"UI generator");
            ui.setName("Validation-"+mode);
            step=3;
            var method=CreateWorldScreen.class.getDeclaredMethod("method_2736");
            method.setAccessible(true);method.invoke(create);
        }else if(step==3 && mc.screen instanceof ConfirmScreen confirm && confirm.getTitle().getString().toLowerCase(Locale.ROOT).contains("experimental")){
            for(var widget:confirm.children()) if(widget instanceof Button b && (b.getMessage().getString().equals("Yes") || b.getMessage().getString().equals("Proceed"))){b.onPress();break;}
        }else if(step==5){msg("PASS "+mode);step=6;mc.stop();}
    }
    private static void verify(MinecraftServer s)throws Exception{
        var world=s.overworld();var pos=world.getSharedSpawnPos();
        var src=s.createCommandSourceStack();
        var dispatcher=s.getCommands().getDispatcher();
        var packs=s.getPackRepository().getSelectedIds();
        msg("selected "+packs+" spawn "+pos);
        int dimensions=0;
        for(var w:s.getAllLevels()){
            require((w.getChunkSource().getGenerator() instanceof SkyBlockChunkGenerator)!=normal,"wrong generator "+w.dimension());
            dimensions++;
        }
        require(dimensions==3,"dimensions");
        require(dispatcher.getRoot().getChild("summontrader")!=null && dispatcher.getRoot().getChild("skyisland")!=null,"commands");
        require(dispatcher.getRoot().getChild("carpetskyadditions")!=null,"Carpet extension command");
        int rules=0;
        for(var field:SkyAdditionsSettings.class.getDeclaredFields()){
            if(field.getAnnotation(carpet.api.settings.Rule.class)==null)continue;
            var result=dispatcher.parse("carpetskyadditions "+field.getName(),src);
            require(!result.getReader().canRead() && result.getContext().getCommand()!=null,"rule "+field.getName());
            if(!normal){
                var name=field.getName();
                String prev=String.valueOf(field.get(null));
                String next=switch(name){
                    case "commandSkyIsland" -> "true";
                    case "renewableDeepslate" -> "no_splash";
                    case "suspiciousSniffers" -> "no_iron";
                    case "foxesSpawnWithSweetBerriesChance" -> "1.0";
                    case "wanderingTraderSpawnRate" -> "6000";
                    case "maxWanderingTraderSpawnChance" -> "0.2";
                    default -> String.valueOf(!Boolean.parseBoolean(prev));
                };
                String prefix="carpetskyadditions "+name+" ";
                dispatcher.execute(prefix+next,src);
                require(String.valueOf(field.get(null)).equals(next),"change "+name+" to "+next);
                dispatcher.execute(prefix+prev,src);
                require(String.valueOf(field.get(null)).equals(prev),"restore "+name+" to "+prev);
            }
            rules++;
        }
        msg("Carpet rules parsed "+rules);require(rules==36,"rule count");
        var file=s.getWorldPath(LevelResource.ROOT).resolve("carpetskyadditions.conf");
        msg("defaults "+Files.exists(file)+" renewableDiamonds="+SkyAdditionsSettings.renewableDiamonds);
        require(SkyAdditionsSettings.renewableDiamonds!=normal,"loaded defaults");
        if(normal){require(!packs.contains("carpetskyadditions:skyblock"),"normal pack");return;}
        require(packs.contains("carpetskyadditions:skyblock")&&packs.contains("carpetskyadditions:skyblock_acacia")==acacia,"packs");
        require(Files.isRegularFile(file),"default rules file");
        int wood=0,other=0,ground=0;
        for(var p:BlockPos.betweenClosed(new BlockPos(pos.getX()-9,60,pos.getZ()-9),new BlockPos(pos.getX()+9,86,pos.getZ()+9))){
            var b=world.getBlockState(p);
            if(b.is(acacia?Blocks.ACACIA_LOG:Blocks.OAK_LOG))wood++;
            if(b.is(acacia?Blocks.OAK_LOG:Blocks.ACACIA_LOG))other++;
            if(b.is(Blocks.GRASS_BLOCK)||b.is(Blocks.DIRT))ground++;
        }
        msg("island wood="+wood+" other="+other+" soil="+ground);
        require(wood>0&&other==0&&ground>0,"tree and platform");
        for(int y=-64;y<120;y++)require(world.getBlockState(new BlockPos(pos.getX()+40,y,pos.getZ())).isAir(),"void at "+y);
        int total=0;List<String> missing=new ArrayList<>();
        for(String entry:Files.readAllLines(Path.of("targets.txt"))){
            String[] pair=entry.split(" ",2);
            var id=ResourceLocation.parse(pair[1]);
            boolean ok=switch(pair[0]){
                case "advancement" -> s.getAdvancements().get(id)!=null;
                case "recipe" -> s.getRecipeManager().byKey(ResourceKey.create(Registries.RECIPE,id)).isPresent();
                case "function" -> s.getFunctions().get(id).isPresent();
                case "loot_table" -> s.reloadableRegistries().getKeys(Registries.LOOT_TABLE).contains(id);
                default -> false;};
            if(!ok)missing.add(entry);
            total++;
        }
        msg("resources "+total+" missing="+missing);require(missing.isEmpty(),"data loading");
        if(!suite.isEmpty()){
            msg("suite="+suite+" seed="+world.getSeed());
            require(world.getSeed()==123456789L,"fixture seed");
            try{
                var m=Class.forName("qa."+suite).getDeclaredMethod("run",MinecraftServer.class,net.minecraft.server.level.ServerPlayer.class,BlockPos.class);
                m.setAccessible(true);m.invoke(null,s,s.getPlayerList().getPlayers().getFirst(),pos);
            }catch(java.lang.reflect.InvocationTargetException e){throw new AssertionError(suite,e.getCause());}
            return;
        }
        for(int i:new int[]{20,21,28,35,86}){
            var book=Items.BOOK.getDefaultInstance();book.set(SkyAdditionsDataComponents.SWIFT_SNEAK_ENCHANTABLE_COMPONENT,true);
            var options=EnchantmentHelper.getAvailableEnchantmentResults(i,book,Stream.empty());
            int rank=options.isEmpty()?0:options.getFirst().level;
            require(options.size()<=1 && rank==(i==20||i==86?0:i==21?1:i==28?2:3),"swift sneak "+i+" rank "+rank);
        }
        msg("Swift Sneak thresholds OK");
        dispatcher.execute("carpetskyadditions renewableDiamonds false",src);
        require(!SkyAdditionsSettings.renewableDiamonds,"change Carpet rule");
        dispatcher.execute("carpetskyadditions renewableDiamonds true",src);
        require(SkyAdditionsSettings.renewableDiamonds,"restore Carpet rule");
        msg("all 36 rules changed and restored");
        var player=s.getPlayerList().getPlayers().getFirst();
        var p0=new BlockPos(pos.getX()+13,80,pos.getZ());
        world.setBlockAndUpdate(p0,Blocks.STONE.defaultBlockState());
        var hand=net.minecraft.world.InteractionHand.MAIN_HAND;
        var thick=net.minecraft.world.item.alchemy.PotionContents.createItemStack(Items.POTION,net.minecraft.world.item.alchemy.Potions.THICK);
        player.setItemInHand(hand,thick);
        var hit=new net.minecraft.world.phys.BlockHitResult(p0.getCenter(),net.minecraft.core.Direction.UP,p0,false);
        thick.useOn(new net.minecraft.world.item.context.UseOnContext(player,hand,hit));
        require(world.getBlockState(p0).is(Blocks.DEEPSLATE),"thick potion");
        world.setBlockAndUpdate(p0,Blocks.GLOWSTONE.defaultBlockState());
        var vine=p0.east();
        world.setBlockAndUpdate(vine,Blocks.VINE.defaultBlockState().setValue(net.minecraft.world.level.block.VineBlock.WEST,true));
        com.jsorrell.carpetskyadditions.helpers.LightningConverter.strike(world,p0);
        require(world.getBlockState(vine).is(Blocks.GLOW_LICHEN),"vine lightning");
        var sand=p0.above(3);
        world.setBlockAndUpdate(sand,Blocks.SAND.defaultBlockState());
        var sapling=sand.above();
        world.setBlockAndUpdate(sapling,Blocks.OAK_SAPLING.defaultBlockState());
        var rand=net.minecraft.util.RandomSource.create(12345);
        for(int i=0;i<70 && world.getBlockState(sapling).is(Blocks.OAK_SAPLING);i++)world.getBlockState(sapling).randomTick(world,sapling,rand);
        require(world.getBlockState(sapling).is(Blocks.DEAD_BUSH),"sapling on sand");
        msg("thick potion, lightning conversion, sand sapling OK");
        var spider=net.minecraft.world.entity.EntityType.SPIDER.spawn(world,p0.above(),net.minecraft.world.entity.EntitySpawnReason.COMMAND);
        player.setItemInHand(hand,Items.POISONOUS_POTATO.getDefaultInstance());
        spider.interact(player,hand);
        require(!world.getEntitiesOfClass(net.minecraft.world.entity.monster.CaveSpider.class,new net.minecraft.world.phys.AABB(p0).inflate(5)).isEmpty(),"cave spider");
        msg("cave spider OK");
        var camel=net.minecraft.world.entity.EntityType.CAMEL.spawn(world,p0.above(6),net.minecraft.world.entity.EntitySpawnReason.COMMAND);
        var rider=net.minecraft.world.entity.EntityType.WANDERING_TRADER.spawn(world,p0.above(6),net.minecraft.world.entity.EntitySpawnReason.COMMAND);
        require(rider.startRiding(camel,true),"mount");
        require(!camel.canBeLeashed()&&!camel.isFood(Items.CACTUS.getDefaultInstance()),"trader camel behavior");
        rider.stopRiding();require(camel.canBeLeashed(),"camel release");
        msg("cave spider and trader camel OK");
        var core=p0.offset(0,10,0);
        for(var q:BlockPos.betweenClosed(core.offset(-2,-2,-2),core.offset(2,2,2))){
            int m=Math.abs(q.getX()-core.getX())+Math.abs(q.getY()-core.getY())+Math.abs(q.getZ()-core.getZ());
            if(m==2||m==1)world.setBlock(q,(m==1?Blocks.CALCITE:Blocks.SMOOTH_BASALT).defaultBlockState(),2);
        }
        world.setBlock(core,Blocks.LAVA.defaultBlockState(),2);
        for(int i=0;i<2000 && world.getBlockState(core).is(Blocks.LAVA);i++)world.getFluidState(core).randomTick(world,core,rand);
        require(world.getBlockState(core).is(Blocks.BUDDING_AMETHYST),"geode");
        msg("renewable budding amethyst OK");
        var anvilPos = p0.offset(6,8,0);
        world.setBlock(anvilPos,Blocks.ANVIL.defaultBlockState(),2);
        var falling=net.minecraft.world.entity.item.FallingBlockEntity.fall(world,anvilPos,Blocks.ANVIL.defaultBlockState());
        falling.setHurtsEntities(2,40);
        var coal=new net.minecraft.world.entity.item.ItemEntity(world,falling.getX(),falling.getY(),falling.getZ(),new net.minecraft.world.item.ItemStack(Items.COAL_BLOCK,64));
        world.addFreshEntity(coal);
        falling.causeFallDamage(8f,1f,world.damageSources().anvil(falling));
        require(coal.getItem().isEmpty() && world.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,new net.minecraft.world.phys.AABB(anvilPos).inflate(2)).stream().anyMatch(drop ->drop.getItem().is(Items.DIAMOND)&&drop.getItem().getCount()==1),"anvil diamond");
        msg("64 coal blocks to one diamond OK");
        if (mode.equals("oak")) {
            var location=world.findNearestMapStructure(net.minecraft.tags.StructureTags.EYE_OF_ENDER_LOCATED,pos,100,false);
            require(location!=null,"locate stronghold");
            var stronghold=world.registryAccess().lookupOrThrow(Registries.STRUCTURE)
                    .getValueOrThrow(net.minecraft.world.level.levelgen.structure.BuiltinStructures.STRONGHOLD);
            var start=world.getChunkAt(location).getStartForStructure(stronghold);
            require(start!=null && start.isValid(),"stronghold structure start "+location);
            var room=start.getPieces().stream().filter(piece->piece.getType()==net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType.STRONGHOLD_PORTAL_ROOM).findFirst().orElseThrow().getBoundingBox();
            int frames=0,spawners=0;
            for(var q:BlockPos.betweenClosed(room.minX(),room.minY(),room.minZ(),room.maxX(),room.maxY(),room.maxZ())){
                var state=world.getBlockState(q);
                if(state.is(Blocks.END_PORTAL_FRAME))frames++;
                if(state.is(Blocks.SPAWNER))spawners++;
            }
            msg("stronghold frames="+frames+" silverfish spawners="+spawners);
            require(frames==12 && spawners==1,"stronghold portal");
            for(var w:s.getAllLevels()){
                if(w==world)continue;
                var column=new BlockPos(120,0,120);
                int nonAir=0;
                for(int y=0;y<125;y++)if(!w.getBlockState(column.atY(y)).isAir())nonAir++;
                msg(w.dimension().location()+" sample nonAir="+nonAir);
                require(nonAir==0,"void dimension "+w.dimension().location());
            }
        }
        if(mode.equals("oak")) Mechanisms.run(s,player,pos);
        int island=dispatcher.execute("skyisland new",src);
        msg("new island "+island);require(island>0,"skyisland new");
        int dist=dispatcher.execute("skyisland locate "+island,src);msg("locate distance "+dist);
        require(dispatcher.execute("skyisland join "+island+" @p",src)==1,"skyisland join");
        int height=player.blockPosition().getY();
        int baseY=acacia?82:63;
        var land=player.blockPosition().atY(baseY);
        require(height>baseY && height<=baseY+12 && BlockPos.betweenClosedStream(land.offset(-5,0,-5),land.offset(5,0,5)).anyMatch(b->world.getBlockState(b).is(Blocks.GRASS_BLOCK)),"island platform at "+baseY+", player at "+height);
        msg("skyisland custom template="+acacia+" y="+height);
        var center=new BlockPos(pos.getX(),92,pos.getZ());
        for(var q:BlockPos.betweenClosed(center.offset(-50,0,-50),center.offset(50,0,50)))world.setBlock(q,Blocks.STONE.defaultBlockState(),2);
        int ok=0;
        for(int i=0;i<4 && ok==0;i++)ok=dispatcher.execute("summontrader",src.withPosition(center.getCenter()));
        msg("summontrader "+ok);require(ok==1,"summontrader");
    }
}
