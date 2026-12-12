package ru.endcontrol;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/** Настройка "портал включён/выключен". Хранится в мире: data/endcontrol.dat */
public final class EndState extends SavedData {
    private static final String KEY = "enabled";

    /** По умолчанию портал ВЫКЛЮЧЕН. */
    private boolean enabled = false;

    public static EndState get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(EndState::new, EndState::load), EndControlMod.MOD_ID);
    }

    private static EndState load(CompoundTag tag, HolderLookup.Provider registries) {
        EndState state = new EndState();
        state.enabled = tag.getBoolean(KEY);
        return state;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putBoolean(KEY, enabled);
        return tag;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean value) {
        enabled = value;
        setDirty();
    }
}
