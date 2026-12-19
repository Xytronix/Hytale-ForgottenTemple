package com.xytronix.forgottentemple.phasing;

import com.hypixel.hytale.protocol.packets.interface_.PortalSummonPageResult;
import com.hypixel.hytale.server.core.io.adapter.PacketAdapters;
import com.hypixel.hytale.server.core.io.adapter.PacketFilter;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import java.lang.foreign.MemorySegment;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Proxy;
import java.util.function.Consumer;
import javax.annotation.Nonnull;

final class SummonWatch {
    private static final String FRAME = "com.hypixel.hytale.protocol.io.PacketFrame";
    private static final String FRAME_FILTER = "com.hypixel.hytale.server.core.io.adapter.PacketFrameFilter";
    private static final String PLAYER_FRAME_FILTER =
            "com.hypixel.hytale.server.core.io.adapter.PlayerPacketFrameFilter";

    private SummonWatch() {}

    @Nonnull
    static Runnable register(@Nonnull Consumer<PlayerRef> onSummon) {
        ClassLoader loader = PacketAdapters.class.getClassLoader();
        Class<?> frame;
        Class<?> frameFilter;
        Class<?> playerFrameFilter;
        try {
            frame = Class.forName(FRAME, false, loader);
            frameFilter = Class.forName(FRAME_FILTER, false, loader);
            playerFrameFilter = Class.forName(PLAYER_FRAME_FILTER, false, loader);
        } catch (ClassNotFoundException noFrames) {
            return registerDecoded(onSummon);
        }
        try {
            return registerFrames(onSummon, frame, frameFilter, playerFrameFilter);
        } catch (ReflectiveOperationException failure) {
            throw new LinkageError("frame filter API changed", failure);
        }
    }

    @SuppressWarnings("removal")
    @Nonnull
    private static Runnable registerDecoded(@Nonnull Consumer<PlayerRef> onSummon) {
        PacketFilter watcher =
                PacketAdapters.registerInbound((PlayerRef player, com.hypixel.hytale.protocol.Packet packet) -> {
                    if (packet instanceof PortalSummonPageResult result && result.summon) {
                        onSummon.accept(player);
                    }
                });
        return () -> PacketAdapters.deregisterInbound(watcher);
    }

    @Nonnull
    private static Runnable registerFrames(
            @Nonnull Consumer<PlayerRef> onSummon,
            @Nonnull Class<?> frame,
            @Nonnull Class<?> frameFilter,
            @Nonnull Class<?> playerFrameFilter)
            throws ReflectiveOperationException {
        MethodHandles.Lookup lookup = MethodHandles.publicLookup();
        MethodHandle type = lookup.findVirtual(frame, "type", MethodType.methodType(Class.class))
                .asType(MethodType.methodType(Class.class, Object.class));
        MethodHandle payload = lookup.findVirtual(frame, "payload", MethodType.methodType(MemorySegment.class))
                .asType(MethodType.methodType(MemorySegment.class, Object.class));
        MethodHandle register = lookup.findStatic(
                PacketAdapters.class,
                "registerInboundPlayerFrameFilter",
                MethodType.methodType(frameFilter, playerFrameFilter));
        MethodHandle deregister = lookup.findStatic(
                PacketAdapters.class, "deregisterInboundFrameFilter", MethodType.methodType(void.class, frameFilter));
        Object filter = Proxy.newProxyInstance(
                SummonWatch.class.getClassLoader(), new Class<?>[] {playerFrameFilter}, (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "test" -> {
                            if ((Class<?>) type.invokeExact(args[1]) == PortalSummonPageResult.class) {
                                MemorySegment body = (MemorySegment) payload.invokeExact(args[1]);
                                PortalSummonPageResult.requireBounds(body, 0);
                                if (PortalSummonPageResult.getSummon(body, 0)) {
                                    onSummon.accept((PlayerRef) args[0]);
                                }
                            }
                            return false;
                        }
                        case "equals" -> {
                            return proxy == args[0];
                        }
                        case "hashCode" -> {
                            return System.identityHashCode(proxy);
                        }
                        case "toString" -> {
                            return "Forgotten Temple summon watcher";
                        }
                        default -> throw new UnsupportedOperationException(method.getName());
                    }
                });
        Object registered;
        try {
            registered = register.invoke(filter);
        } catch (RuntimeException | Error e) {
            throw e;
        } catch (Throwable t) {
            throw new IllegalStateException(t);
        }
        return () -> {
            try {
                deregister.invoke(registered);
            } catch (RuntimeException | Error e) {
                throw e;
            } catch (Throwable t) {
                throw new IllegalStateException(t);
            }
        };
    }
}
