package com.example.mineprogress;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;

/** Plays a sound that only this player hears. */
final class Sounds {
    static void play(ServerPlayer player, SoundEvent sound) {
        player.playNotifySound(sound, SoundSource.PLAYERS, 1.0f, 1.0f);
    }
}
