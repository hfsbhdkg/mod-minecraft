package com.lettersurvival.client;

import com.lettersurvival.LetterSurvivalMod;
import com.lettersurvival.game.GameManager;
import com.lettersurvival.network.ModNetwork;
import com.lettersurvival.network.SyncBlockLettersPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.CustomizeGuiOverlayEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Mod.EventBusSubscriber(modid = LetterSurvivalMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public class ClientEvents {
    private static String lastSyncedLanguage = "";
    private static int pendingSyncDelayTicks = -1;

    @SubscribeEvent
    public static void onClientLogin(ClientPlayerNetworkEvent.LoggingIn event) {
        ClientGameState.reset();
        lastSyncedLanguage = "";
        pendingSyncDelayTicks = 15; // Send language block map shortly after joining
    }

    @SubscribeEvent
    public static void onClientLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        ClientGameState.reset();
        lastSyncedLanguage = "";
        pendingSyncDelayTicks = -1;
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            return;
        }

        ClientGameState.onClientTick();

        if (pendingSyncDelayTicks > 0) {
            pendingSyncDelayTicks--;
            if (pendingSyncDelayTicks == 0) {
                syncLocalizedBlockLetters(mc);
            }
        } else {
            String currentLang = mc.getLanguageManager().getSelected();
            if (!currentLang.equals(lastSyncedLanguage)) {
                syncLocalizedBlockLetters(mc);
            }
        }
    }

    @SubscribeEvent
    public static void onRenderHud(CustomizeGuiOverlayEvent.Chat event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || mc.player == null) {
            return;
        }
        ClientGameHud.render(event.getGuiGraphics());
    }

    private static void syncLocalizedBlockLetters(Minecraft mc) {
        String currentLang = mc.getLanguageManager().getSelected();
        lastSyncedLanguage = currentLang;

        Map<ResourceLocation, Character> map = new HashMap<>();
        Set<Character> letterSet = new HashSet<>();

        for (Block block : BuiltInRegistries.BLOCK) {
            ResourceLocation key = BuiltInRegistries.BLOCK.getKey(block);
            String translatedName = I18n.get(block.getDescriptionId());
            char firstLetter = GameManager.extractFirstLetter(translatedName);
            if (firstLetter != 0) {
                map.put(key, firstLetter);
                letterSet.add(firstLetter);
            }
        }

        List<Character> sortedLetters = new ArrayList<>(letterSet);
        Collections.sort(sortedLetters);
        StringBuilder alphabetBuilder = new StringBuilder(sortedLetters.size());
        for (char c : sortedLetters) {
            alphabetBuilder.append(c);
        }

        ModNetwork.sendToServer(new SyncBlockLettersPacket(map, alphabetBuilder.toString()));
    }
}
