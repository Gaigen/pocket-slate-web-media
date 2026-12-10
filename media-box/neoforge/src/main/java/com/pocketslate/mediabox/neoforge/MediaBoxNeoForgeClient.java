package com.pocketslate.mediabox.neoforge;

import com.pocketslate.mediabox.MediaBox;
import com.pocketslate.mediabox.client.MediaBoxClient;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;

@Mod(value = MediaBox.MOD_ID, dist = Dist.CLIENT)
public final class MediaBoxNeoForgeClient {
    public MediaBoxNeoForgeClient() { MediaBoxClient.initialize(); }
}
