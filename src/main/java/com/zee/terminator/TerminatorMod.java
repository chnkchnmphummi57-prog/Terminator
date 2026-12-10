package com.zee.terminator;

import com.zee.terminator.command.TerminatorCommands;
import com.zee.terminator.entity.ModEntityTypes;
import com.zee.terminator.TerminatorRuntime;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class TerminatorMod implements ModInitializer {
    public static final String MOD_ID = "terminator";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    @Override
    public void onInitialize() {
        ModEntityTypes.initialize();
        CommandRegistrationCallback.EVENT.register(TerminatorCommands::register);
        TerminatorRuntime.initialize();
        LOGGER.info("TERMINATOR {} initialized", "0.3.0");
    }
}
