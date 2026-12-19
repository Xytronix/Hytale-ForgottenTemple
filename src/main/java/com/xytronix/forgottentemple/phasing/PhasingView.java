package com.xytronix.forgottentemple.phasing;

import com.hypixel.hytale.assetstore.event.LoadedAssetsEvent;
import com.hypixel.hytale.logger.HytaleLogger;
import com.hypixel.hytale.protocol.CachedPacket;
import com.hypixel.hytale.protocol.Packet;
import com.hypixel.hytale.protocol.ToClientPacket;
import com.hypixel.hytale.protocol.packets.world.PlaySoundEvent3D;
import com.hypixel.hytale.protocol.packets.world.ServerSetBlock;
import com.hypixel.hytale.protocol.packets.world.ServerSetBlocks;
import com.hypixel.hytale.protocol.packets.world.SetBlockCmd;
import com.hypixel.hytale.protocol.packets.world.SetChunk;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType;
import com.hypixel.hytale.server.core.asset.type.soundevent.config.SoundEvent;
import com.hypixel.hytale.server.core.io.PacketHandler;
import com.hypixel.hytale.server.core.io.adapter.PacketAdapters;
import com.hypixel.hytale.server.core.io.adapter.PacketFilter;
import com.hypixel.hytale.server.core.io.handlers.game.GamePacketHandler;
import com.hypixel.hytale.server.core.plugin.JavaPlugin;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.World;
import com.xytronix.forgottentemple.lab.TempleLabState;
import java.lang.foreign.MemorySegment;
import java.util.Collections;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.LongAdder;
import java.util.logging.Level;
import javax.annotation.Nonnull;
import javax.annotation.Nullable;

public final class PhasingView {
    private static final HytaleLogger LOGGER = HytaleLogger.forEnclosingClass();
    private static final long RETRY_NANOS = 2_000_000_000L;
    private static final Object UNCHANGED = new Object();
    private static final long WARN_INTERVAL_NANOS = 60_000_000_000L;
    private static final java.util.concurrent.atomic.AtomicLong NEXT_WARN =
            new java.util.concurrent.atomic.AtomicLong();

    private static final Filter FILTER = new Filter();
    private static final ThreadLocal<Scratch> SCRATCH = ThreadLocal.withInitial(Scratch::new);
    private static final Map<Object, SectionInfo> INFOS = Collections.synchronizedMap(new WeakHashMap<>());

    private static volatile ViewRules rules;
    private static volatile long nextRetry;
    private static volatile boolean registered;

    static final LongAdder SET_CHUNK_SEEN = new LongAdder();
    static final LongAdder SET_CHUNK_PHASED = new LongAdder();
    static final LongAdder SET_CHUNK_REWRITTEN = new LongAdder();
    static final LongAdder COORD_MISSES = new LongAdder();
    static final LongAdder VIEW_HITS = new LongAdder();
    static final LongAdder VIEW_MISSES = new LongAdder();
    static final LongAdder SET_BLOCK_REWRITTEN = new LongAdder();
    static final LongAdder FILTER_NANOS = new LongAdder();
    static final LongAdder SET_CHUNK_NANOS = new LongAdder();
    static final LongAdder REWRITE_NANOS = new LongAdder();
    static final LongAdder REFRESHES = new LongAdder();
    static final LongAdder FAILURES = new LongAdder();

    private PhasingView() {}

    static void register(@Nonnull JavaPlugin plugin) {
        plugin.getEventRegistry().register(LoadedAssetsEvent.class, BlockType.class, (java.util.function.Consumer<
                        LoadedAssetsEvent<
                                String,
                                BlockType,
                                com.hypixel.hytale.assetstore.map.BlockTypeAssetMap<String, BlockType>>>)
                event -> invalidate());
        Phasing.store().addListener(PhasingView::refreshOnline);
        PacketAdapters.registerOutbound(FILTER);
        registered = true;
    }

    static void shutdown() {
        if (registered) {
            registered = false;
            PacketAdapters.deregisterOutbound(FILTER);
        }
        INFOS.clear();
        rules = null;
    }

    public static void refresh(@Nonnull PlayerRef player) {
        World world = worldOf(player);
        if (world == null || !TempleLabState.isTempleWorld(world)) {
            return;
        }
        ViewRules current = rules();
        if (current == null) {
            return;
        }
        var tracker = player.getChunkTracker();
        for (ViewRules.Section section : current.sections()) {
            tracker.removeForReload(section.sx, section.sy, section.sz);
        }
        REFRESHES.increment();
    }

    public static void refreshAll() {
        Universe universe = Universe.get();
        if (universe == null) {
            return;
        }
        for (World world : universe.getWorlds().values()) {
            if (TempleLabState.isTempleWorld(world)) {
                for (PlayerRef player : world.getPlayerRefs()) {
                    refresh(player);
                }
            }
        }
    }

    private static void refreshOnline(@Nonnull UUID uuid) {
        Universe universe = Universe.get();
        PlayerRef player = universe == null || !Phasing.isEnabled() ? null : universe.getPlayer(uuid);
        if (player != null) {
            refresh(player);
        }
    }

    @Nullable
    private static World worldOf(@Nonnull PlayerRef player) {
        UUID worldUuid = player.getWorldUuid();
        Universe universe = Universe.get();
        return worldUuid == null || universe == null ? null : universe.getWorld(worldUuid);
    }

    private static void invalidate() {
        synchronized (PhasingView.class) {
            rules = null;
            nextRetry = 0;
            INFOS.clear();
            fenceSparks = -1;
        }
    }

    @Nullable
    static ViewRules rules() {
        ViewRules current = rules;
        if (current != null && (current.complete || System.nanoTime() < nextRetry)) {
            return current;
        }
        synchronized (PhasingView.class) {
            current = rules;
            if (current != null && (current.complete || System.nanoTime() < nextRetry)) {
                return current;
            }
            ViewRules built;
            try {
                built = ViewRules.build(PhaseRules.all(), PhasingView::blockId);
            } catch (RuntimeException | LinkageError failure) {
                LOGGER.at(Level.WARNING).withCause(failure).log("Phasing view: cannot build the phased cells");
                nextRetry = System.nanoTime() + RETRY_NANOS;
                return current;
            }
            if (!built.complete) {
                nextRetry = System.nanoTime() + RETRY_NANOS;
                if (current == null) {
                    LOGGER.at(Level.WARNING).log(
                            "Phasing view: some phased block looks do not resolve yet (%d cells usable)",
                            built.cellCount);
                }
            }
            if (current == null || current.cellCount != built.cellCount) {
                INFOS.clear();
                rules = built;
                return built;
            }
            return current;
        }
    }

    private static int blockId(@Nonnull String block, @Nullable String state) {
        try {
            var map = BlockType.getAssetMap();
            if (map == null) {
                return -1;
            }
            String key = block;
            if (state != null) {
                BlockType base = map.getAsset(block);
                key = base == null ? null : base.getBlockKeyForState(state);
            }
            return key == null ? -1 : map.getIndex(key);
        } catch (RuntimeException failure) {
            return -1;
        }
    }

    @Nonnull
    static String stats() {
        long seen = SET_CHUNK_SEEN.sum();
        long hits = VIEW_HITS.sum();
        long misses = VIEW_MISSES.sum();
        return String.format(
                "vstats setChunkSeen=%d phased=%d rewritten=%d coordMisses=%d viewHits=%d viewMisses=%d hitRate=%.3f"
                        + " setBlockRewritten=%d refreshes=%d filterMs=%.3f setChunkMs=%.3f usPerSetChunk=%.3f"
                        + " rewriteMs=%.3f usPerRewrite=%.3f infos=%d failures=%d",
                seen,
                SET_CHUNK_PHASED.sum(),
                SET_CHUNK_REWRITTEN.sum(),
                COORD_MISSES.sum(),
                hits,
                misses,
                hits + misses == 0 ? 0.0 : hits / (double) (hits + misses),
                SET_BLOCK_REWRITTEN.sum(),
                REFRESHES.sum(),
                FILTER_NANOS.sum() / 1e6,
                SET_CHUNK_NANOS.sum() / 1e6,
                seen == 0 ? 0.0 : SET_CHUNK_NANOS.sum() / 1e3 / seen,
                REWRITE_NANOS.sum() / 1e6,
                misses == 0 ? 0.0 : REWRITE_NANOS.sum() / 1e3 / misses,
                INFOS.size(),
                FAILURES.sum());
    }

    static void resetStats() {
        for (LongAdder a : new LongAdder[] {
            SET_CHUNK_SEEN,
            SET_CHUNK_PHASED,
            SET_CHUNK_REWRITTEN,
            COORD_MISSES,
            VIEW_HITS,
            VIEW_MISSES,
            SET_BLOCK_REWRITTEN,
            FILTER_NANOS,
            SET_CHUNK_NANOS,
            REWRITE_NANOS,
            REFRESHES,
            FAILURES
        }) {
            a.reset();
        }
    }

    private static final class SectionInfo {
        @Nullable
        final ViewRules rules;

        @Nullable
        final ViewRules.Section section;

        final ConcurrentHashMap<Long, Object> views;

        SectionInfo(@Nullable ViewRules rules, @Nullable ViewRules.Section section) {
            this.rules = rules;
            this.section = section;
            this.views = section == null ? null : new ConcurrentHashMap<>(4);
        }
    }

    private static void warnFailure(RuntimeException failure) {
        FAILURES.increment();
        long now = System.nanoTime();
        long next = NEXT_WARN.get();
        if ((next == 0 || now - next >= 0) && NEXT_WARN.compareAndSet(next, now + WARN_INTERVAL_NANOS)) {
            LOGGER.at(Level.WARNING).withCause(failure).log(
                    "Phasing view: rewrite failed, sending the world (%d failures so far, next log in 60 s at most)",
                    FAILURES.sum());
        }
    }

    private static final class Scratch {
        boolean writing;
        byte[] bytes = new byte[0];
        MemorySegment segment = MemorySegment.ofArray(bytes);
        int[] blocks;
        int[] fillers;
        int[] rotations;

        MemorySegment fill(CachedPacket<?> packet) {
            int size = packet.computeSize();
            if (bytes.length < size) {
                bytes = new byte[Math.max(size, bytes.length * 2)];
                segment = MemorySegment.ofArray(bytes);
            }
            packet.serialize(segment, 0);
            return segment;
        }

        void arrays() {
            if (blocks == null) {
                blocks = new int[SectionCodec.SIZE];
                fillers = new int[SectionCodec.SIZE];
                rotations = new int[SectionCodec.SIZE];
            }
        }
    }

    private static final class Filter implements PacketFilter {
        @Override
        public boolean test(PacketHandler handler, Packet packet) {
            CachedPacket<?> cached = null;
            if (packet instanceof PlaySoundEvent3D sound) {
                return dropFenceSparks(handler, sound);
            }
            if (packet instanceof CachedPacket<?> c) {
                if (c.getPacketType() != SetChunk.class) {
                    return false;
                }
                cached = c;
            } else if (!(packet instanceof SetChunk)
                    && !(packet instanceof ServerSetBlock)
                    && !(packet instanceof ServerSetBlocks)) {
                return false;
            }
            if (!Phasing.isEnabled() || !(handler instanceof GamePacketHandler game)) {
                return false;
            }
            Scratch scratch = SCRATCH.get();
            if (scratch.writing) {
                return false;
            }
            long start = System.nanoTime();
            boolean setChunk = cached != null || packet instanceof SetChunk;
            try {
                PlayerRef player = game.getPlayerRef();
                if (player == null || !Phasing.isActive(worldOf(player))) {
                    return false;
                }
                ViewRules current = rules();
                if (current == null) {
                    return false;
                }
                ToClientPacket replacement;
                if (setChunk) {
                    SET_CHUNK_SEEN.increment();
                    replacement = cached != null
                            ? rewriteCached(current, player.getUuid(), cached, scratch)
                            : rewriteChunk(current, player.getUuid(), (SetChunk) packet, scratch);
                } else if (packet instanceof ServerSetBlock single) {
                    replacement = rewriteBlock(current, player.getUuid(), single);
                } else {
                    replacement = rewriteBlocks(current, player.getUuid(), (ServerSetBlocks) packet);
                }
                if (replacement == null) {
                    return false;
                }
                scratch.writing = true;
                try {
                    handler.writeNoCache(replacement);
                } finally {
                    scratch.writing = false;
                }
                return true;
            } catch (RuntimeException failure) {
                warnFailure(failure);
                return false;
            } finally {
                long took = System.nanoTime() - start;
                FILTER_NANOS.add(took);
                if (setChunk) {
                    SET_CHUNK_NANOS.add(took);
                }
            }
        }
    }

    private static volatile int fenceSparks = -1;

    private static boolean dropFenceSparks(PacketHandler handler, PlaySoundEvent3D sound) {
        if (!Phasing.isEnabled() || !(handler instanceof GamePacketHandler game)) {
            return false;
        }
        int sparks = fenceSparks;
        if (sparks < 0) {
            sparks = SoundEvent.getAssetMap().getIndex(FenceGate.SPARKS_SOUND);
            if (sparks < 0) {
                return false;
            }
            fenceSparks = sparks;
        }
        var at = sound.position;
        if (sound.soundEventIndex != sparks || at == null || !FenceGate.isFenceSound(at.x, at.y, at.z)) {
            return false;
        }
        try {
            PlayerRef player = game.getPlayerRef();
            return player != null
                    && Phasing.isActive(worldOf(player))
                    && Phasing.level(player.getUuid(), LabStations.POWER) >= 1;
        } catch (RuntimeException failure) {
            warnFailure(failure);
            return false;
        }
    }

    @Nullable
    private static ToClientPacket rewriteCached(
            ViewRules current, UUID player, CachedPacket<?> cached, Scratch scratch) {
        SectionInfo info = INFOS.get(cached);
        boolean filled = false;
        if (info == null || info.rules != current) {
            COORD_MISSES.increment();
            MemorySegment mem = scratch.fill(cached);
            filled = true;
            ViewRules.Section section = ViewGrid.isMain(mem)
                    ? current.section(SetChunk.getX(mem, 0), SetChunk.getY(mem, 0), SetChunk.getZ(mem, 0))
                    : null;
            info = new SectionInfo(current, section);
            INFOS.put(cached, info);
        }
        ViewRules.Section section = info.section;
        if (section == null) {
            return null;
        }
        SET_CHUNK_PHASED.increment();
        long signature = section.signature(key -> Phasing.level(player, key));
        Object view = info.views.get(signature);
        if (view == null) {
            VIEW_MISSES.increment();
            long start = System.nanoTime();
            SetChunk chunk = SetChunk.toObject(filled ? scratch.segment : scratch.fill(cached), 0);
            view = render(section, signature, chunk, scratch);
            Object raced = info.views.putIfAbsent(signature, view);
            if (raced != null) {
                view = raced;
            }
            REWRITE_NANOS.add(System.nanoTime() - start);
        } else {
            VIEW_HITS.increment();
        }
        if (view == UNCHANGED) {
            return null;
        }
        SET_CHUNK_REWRITTEN.increment();
        return (ToClientPacket) view;
    }

    @Nullable
    private static ToClientPacket rewriteChunk(ViewRules current, UUID player, SetChunk chunk, Scratch scratch) {
        if (!ViewGrid.isMain(chunk)) {
            return null;
        }
        ViewRules.Section section = current.section(chunk.x, chunk.y, chunk.z);
        if (section == null) {
            return null;
        }
        SET_CHUNK_PHASED.increment();
        long signature = section.signature(key -> Phasing.level(player, key));
        SectionInfo info = chunk.data == null ? null : INFOS.get(chunk.data);
        if ((info == null || info.rules != current) && chunk.data != null) {
            info = new SectionInfo(current, section);
            INFOS.put(chunk.data, info);
        }
        Object view = info == null ? null : info.views.get(signature);
        if (view == null) {
            VIEW_MISSES.increment();
            long start = System.nanoTime();
            view = render(section, signature, chunk, scratch);
            if (info != null) {
                info.views.putIfAbsent(signature, view);
            }
            REWRITE_NANOS.add(System.nanoTime() - start);
        } else {
            VIEW_HITS.increment();
        }
        if (view == UNCHANGED) {
            return null;
        }
        SET_CHUNK_REWRITTEN.increment();
        return (ToClientPacket) view;
    }

    @Nonnull
    private static Object render(ViewRules.Section section, long signature, SetChunk chunk, Scratch scratch) {
        scratch.arrays();
        if (chunk.data == null) {
            java.util.Arrays.fill(scratch.blocks, 0);
            java.util.Arrays.fill(scratch.fillers, 0);
            java.util.Arrays.fill(scratch.rotations, 0);
        } else {
            SectionCodec.decode(chunk.data, scratch.blocks, scratch.fillers, scratch.rotations);
        }
        if (!section.apply(signature, scratch.blocks, scratch.fillers, scratch.rotations)) {
            return UNCHANGED;
        }
        SetChunk copy = new SetChunk(chunk);
        copy.data = SectionCodec.encode(scratch.blocks, scratch.fillers, scratch.rotations);
        copy.localLight = null;
        copy.globalLight = null;
        return CachedPacket.cache(copy);
    }

    @Nullable
    private static ServerSetBlock rewriteBlock(ViewRules current, UUID player, ServerSetBlock packet) {
        if (!ViewGrid.isMain(packet)) {
            return null;
        }
        ViewRules.Section section = current.section(packet.x >> 5, packet.y >> 5, packet.z >> 5);
        if (section == null) {
            return null;
        }
        ViewRules.Position position = section.at(SectionCodec.index(packet.x, packet.y, packet.z));
        if (position == null || !position.isKnown(packet.blockId)) {
            return null;
        }
        ViewRules.Resolved look = position.look(section.levelsOf(section.signature(key -> Phasing.level(player, key))));
        int filler = look.filler() >= 0 ? look.filler() : packet.filler;
        int rotation = look.rotation() >= 0 ? look.rotation() : packet.rotation;
        if (look.block() == packet.blockId && filler == packet.filler && rotation == packet.rotation) {
            return null;
        }
        ServerSetBlock copy = new ServerSetBlock(packet);
        copy.blockId = look.block();
        copy.filler = (short) filler;
        copy.rotation = (byte) rotation;
        SET_BLOCK_REWRITTEN.increment();
        return copy;
    }

    @Nullable
    private static ServerSetBlocks rewriteBlocks(ViewRules current, UUID player, ServerSetBlocks packet) {
        if (!ViewGrid.isMain(packet)) {
            return null;
        }
        ViewRules.Section section = current.section(packet.x, packet.y, packet.z);
        if (section == null) {
            return null;
        }
        int[] levels = null;
        SetBlockCmd[] cmds = null;
        for (int i = 0; i < packet.cmds.length; i++) {
            SetBlockCmd cmd = packet.cmds[i];
            ViewRules.Position position = section.at(cmd.index & 0x7FFF);
            if (position == null || !position.isKnown(cmd.blockId)) {
                continue;
            }
            if (levels == null) {
                levels = section.levelsOf(section.signature(key -> Phasing.level(player, key)));
            }
            ViewRules.Resolved look = position.look(levels);
            int filler = look.filler() >= 0 ? look.filler() : cmd.filler;
            int rotation = look.rotation() >= 0 ? look.rotation() : cmd.rotation;
            if (look.block() == cmd.blockId && filler == cmd.filler && rotation == cmd.rotation) {
                continue;
            }
            if (cmds == null) {
                cmds = packet.cmds.clone();
            }
            SetBlockCmd copy = new SetBlockCmd(cmd);
            copy.blockId = look.block();
            copy.filler = (short) filler;
            copy.rotation = (byte) rotation;
            cmds[i] = copy;
        }
        if (cmds == null) {
            return null;
        }
        ServerSetBlocks copy = new ServerSetBlocks(packet);
        copy.cmds = cmds;
        SET_BLOCK_REWRITTEN.increment();
        return copy;
    }
}
