package ru.endcontrol;

import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;

@Mod(EndControlMod.MOD_ID)
public final class EndControlMod {
    public static final String MOD_ID = "endcontrol";

    public EndControlMod() {
        // Всё происходит на стороне сервера (в одиночной игре это встроенный сервер).
        NeoForge.EVENT_BUS.addListener(EndCommand::register);
        NeoForge.EVENT_BUS.addListener(EyeBlocker::onUseItemOnBlock);
        NeoForge.EVENT_BUS.addListener(TravelBlocker::onTravelToDimension);
        NeoForge.EVENT_BUS.addListener(TravelBlocker::onPlayerTick);
    }
}
