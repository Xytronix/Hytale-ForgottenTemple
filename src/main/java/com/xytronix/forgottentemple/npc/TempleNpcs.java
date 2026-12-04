package com.xytronix.forgottentemple.npc;

import com.hypixel.hytale.assetstore.map.AssetMapWithIndexes;
import com.hypixel.hytale.builtin.tagset.TagSetPlugin;
import com.hypixel.hytale.builtin.tagset.config.NPCGroup;
import com.hypixel.hytale.component.Component;
import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import com.hypixel.hytale.server.npc.role.Role;
import it.unimi.dsi.fastutil.ints.IntSet;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import javax.annotation.Nonnull;
import javax.annotation.Nullable;

public final class TempleNpcs {

    static final String[] NPC_CLASSES = {
        "com.hypixel.hytale.server.npc.components.NPCComponent", "com.hypixel.hytale.server.npc.entities.NPCEntity"
    };

    private final String npcClassName;
    private final ComponentType<EntityStore, Component<EntityStore>> componentType;
    private final MethodHandle getRole;

    private TempleNpcs(
            String npcClassName,
            ComponentType<EntityStore, Component<EntityStore>> componentType,
            MethodHandle getRole) {
        this.npcClassName = npcClassName;
        this.componentType = componentType;
        this.getRole = getRole;
    }

    @Nonnull
    public static TempleNpcs resolve() {
        return resolve(TempleNpcs.class.getClassLoader());
    }

    @Nonnull
    @SuppressWarnings("unchecked")
    static TempleNpcs resolve(ClassLoader loader) {
        IllegalStateException failure = new IllegalStateException("no supported NPC API found");
        for (String name : NPC_CLASSES) {
            try {
                MethodHandle[] handles = handles(name, loader);
                Object componentType = handles[0].invoke();
                if (componentType == null) {
                    throw new IllegalStateException(name + ".getComponentType() returned null");
                }
                return new TempleNpcs(
                        name, (ComponentType<EntityStore, Component<EntityStore>>) componentType, handles[1]);
            } catch (Throwable cause) {
                failure.addSuppressed(cause);
            }
        }
        throw failure;
    }

    static MethodHandle[] handles(String name, ClassLoader loader) throws ReflectiveOperationException {
        MethodHandles.Lookup lookup = MethodHandles.publicLookup();
        Class<?> type = Class.forName(name, false, loader);
        MethodHandle getComponentType =
                lookup.findStatic(type, "getComponentType", MethodType.methodType(ComponentType.class));
        MethodHandle getRole = lookup.findVirtual(type, "getRole", MethodType.methodType(Role.class))
                .asType(MethodType.methodType(Object.class, Object.class));
        return new MethodHandle[] {getComponentType, getRole};
    }

    static final String PASSIVE_GROUP = "Passive";
    static final String NEUTRAL_GROUP = "Neutral";
    static final String AGGRESSIVE_GROUP = "Aggressive";

    @Nullable
    public TempleNpcGroup group(@Nonnull Role role) {
        String roleName = role.getRoleName();
        TempleNpcGroup listed = TempleNpcGroup.of(roleName);
        if (listed != null) {
            return listed;
        }
        int roleIndex = role.getRoleIndex();
        return TempleNpcGroup.of(
                roleName,
                inNpcGroup(PASSIVE_GROUP, roleIndex) || inNpcGroup(NEUTRAL_GROUP, roleIndex),
                inNpcGroup(AGGRESSIVE_GROUP, roleIndex));
    }

    static boolean inNpcGroup(@Nonnull String group, int roleIndex) {
        int groupIndex = NPCGroup.getAssetMap().getIndex(group);
        if (groupIndex == AssetMapWithIndexes.NOT_FOUND) {
            return false;
        }
        IntSet members = TagSetPlugin.get(NPCGroup.class).getSet(groupIndex);
        return members != null && members.contains(roleIndex);
    }

    public String npcClassName() {
        return npcClassName;
    }

    public ComponentType<EntityStore, Component<EntityStore>> componentType() {
        return componentType;
    }

    @Nullable
    public Role role(@Nonnull Store<EntityStore> store, @Nonnull Ref<EntityStore> ref) {
        Component<EntityStore> npc = store.getComponent(ref, componentType);
        if (npc == null) {
            return null;
        }
        try {
            return (Role) (Object) getRole.invokeExact((Object) npc);
        } catch (RuntimeException | Error failure) {
            throw failure;
        } catch (Throwable failure) {
            throw new IllegalStateException(failure);
        }
    }
}
