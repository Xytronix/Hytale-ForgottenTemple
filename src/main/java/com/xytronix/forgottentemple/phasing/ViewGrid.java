package com.xytronix.forgottentemple.phasing;

import com.hypixel.hytale.protocol.packets.world.ServerSetBlock;
import com.hypixel.hytale.protocol.packets.world.ServerSetBlocks;
import com.hypixel.hytale.protocol.packets.world.SetChunk;
import java.lang.foreign.MemorySegment;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.invoke.VarHandle;
import javax.annotation.Nonnull;

final class ViewGrid {
    private static final VarHandle SET_CHUNK = field(SetChunk.class);
    private static final VarHandle SET_BLOCK = field(ServerSetBlock.class);
    private static final VarHandle SET_BLOCKS = field(ServerSetBlocks.class);
    private static final MethodHandle CACHED;

    static {
        MethodHandle handle = null;
        try {
            handle = MethodHandles.publicLookup()
                    .findStatic(
                            SetChunk.class,
                            "getChunkGridNetworkId",
                            MethodType.methodType(int.class, MemorySegment.class, int.class));
        } catch (ReflectiveOperationException | LinkageError absent) {
        }
        CACHED = handle;
    }

    private ViewGrid() {}

    private static VarHandle field(Class<?> type) {
        try {
            return MethodHandles.publicLookup().findVarHandle(type, "chunkGridNetworkId", int.class);
        } catch (ReflectiveOperationException | LinkageError absent) {
            return null;
        }
    }

    static boolean isMain(@Nonnull SetChunk packet) {
        return SET_CHUNK == null || (int) SET_CHUNK.get(packet) == 0;
    }

    static boolean isMain(@Nonnull ServerSetBlock packet) {
        return SET_BLOCK == null || (int) SET_BLOCK.get(packet) == 0;
    }

    static boolean isMain(@Nonnull ServerSetBlocks packet) {
        return SET_BLOCKS == null || (int) SET_BLOCKS.get(packet) == 0;
    }

    static boolean isMain(@Nonnull MemorySegment setChunk) {
        if (CACHED == null) {
            return true;
        }
        try {
            return (int) CACHED.invokeExact(setChunk, 0) == 0;
        } catch (Throwable t) {
            return true;
        }
    }
}
