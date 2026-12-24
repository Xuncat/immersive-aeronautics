package com.immersiveaeronautics.multiblock;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.immersiveaeronautics.machine.MachineKind;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.zip.GZIPInputStream;

import static com.immersiveaeronautics.multiblock.IndustrialPort.Type.*;

/** Production templates share their port manifest with the model exporter. */
public final class WorkshopMultiblock extends IndustrialMultiblock {
    private final String id;

    private record Fitting(int x, int y, int z, IndustrialPort.Type kind, String role, Direction face) {}

    private static final Map<String,Fitting[]> FITTINGS = readData("ports",new TypeToken<>() {});

    static WorkshopMultiblock production(String name, MachineKind kind, int width, int height, boolean resistant) {
        String id = "workshop_layout_" + name;
        return new WorkshopMultiblock(id,kind,width,height,resistant,ports(Objects.requireNonNull(FITTINGS.get(id),id)));
    }

    private WorkshopMultiblock(String id, MachineKind kind, int width, int height, boolean resistant,
                               Map<BlockPos,IndustrialPort> ports) {
        super(id, kind, new BlockPos(width/2,1,1), ports.entrySet().stream()
                        .filter(e -> e.getValue().type()==REDSTONE).findFirst().orElseThrow().getKey(),
                new BlockPos(width,height,3), resistant, ports);
        this.id = id;
    }

    @Override public boolean createStructure(Level level, BlockPos pos, Direction side, Player player) {
        if (super.createStructure(level,pos,side,player)) return true;
        // IE normally takes the clicked face as the front. On side controls try both handed builds.
        if (level.isClientSide || !side.getAxis().isHorizontal() || ports().get(getTriggerOffset()).face()!=Direction.WEST)
            return false;
        return super.createStructure(level,pos,side.getCounterClockWise(),player)
                || super.createStructure(level,pos,side.getClockWise(),player);
    }

    private static Map<BlockPos,IndustrialPort> ports(Fitting[] fittings) {
        var ports = new HashMap<BlockPos,IndustrialPort>();
        for (var f : fittings)
            ports.put(new BlockPos(f.x,f.y,f.z), new IndustrialPort(f.kind,f.role,f.face));
        return ports;
    }

    public String modelId() { return id; }

    // Only load collision on the server. Client vertex arrays live in a separate resource.
    public static <T> T readData(String name, TypeToken<T> type) {
        String path = "/ia_workshop/"+name+".json.gz";
        try (var stream = Objects.requireNonNull(WorkshopMultiblock.class.getResourceAsStream(path),path);
             var reader = new InputStreamReader(new GZIPInputStream(stream), StandardCharsets.UTF_8)) {
            return new Gson().fromJson(reader,type);
        } catch (IOException ex) {
            throw new IllegalStateException(path,ex);
        }
    }

    private static final class Bodies {
        static final Map<String,int[][]> BOXES = readData("bodies",new TypeToken<>() {});
    }

    IndustrialBody.Model body() {
        var boxes = Arrays.stream(Bodies.BOXES.get(id))
                .map(b -> new IndustrialBody.Box(IndustrialBody.Finish.CAST,b[0],b[1],b[2],b[3],b[4],b[5]))
                .toList();
        return new IndustrialBody.Model(boxes,List.of());
    }
}
