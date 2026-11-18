package io.github.radishsprouts.mapscribble.map.api;

import java.util.Optional;

/**
 * 入っている MOD の版を、ローダーの公開 API で読む（設計書 13.4.2）。
 *
 * <p>Forge・NeoForge は、ゲームの起動より前（Mixin の適用判定の時）にも埋まっている「読み込み前の MOD の一覧」
 * （{@code LoadingModList}）から引く。読めない時は空を返す（連携は「入っていない」扱いになる）。
 */
public final class ModVersions {
    private ModVersions() {
    }

    /**
     * MOD の版の文字列（jar の中の版）。
     *
     * @param modId MOD の ID（{@link MapShape#modId()}）
     * @return 入っていない・読めない時は空
     */
    public static Optional<String> version(String modId) {
        try {
            return read(modId);
        } catch (RuntimeException | LinkageError e) {
            // ローダーの内部が想定と違う等。読めなかっただけで、ゲームは止めない
            return Optional.empty();
        }
    }

    //? if fabric {
    private static Optional<String> read(String id) {
        return net.fabricmc.loader.api.FabricLoader.getInstance().getModContainer(id)
                .map(container -> container.getMetadata().getVersion().getFriendlyString());
    }
    //?} elif neoforge {
    /*private static Optional<String> read(String id) {
        //? if >=1.21.11 {
        net.neoforged.fml.loading.FMLLoader loader = net.neoforged.fml.loading.FMLLoader.getCurrentOrNull();
        if (loader == null) {
            return Optional.empty();
        }
        net.neoforged.fml.loading.LoadingModList list = loader.getLoadingModList();
        //?} else {
        net.neoforged.fml.loading.LoadingModList list = net.neoforged.fml.loading.FMLLoader.getLoadingModList();
        //?}
        if (list == null) {
            return Optional.empty();
        }
        net.neoforged.fml.loading.moddiscovery.ModFileInfo file = list.getModFileById(id);
        if (file == null) {
            return Optional.empty();
        }
        for (net.neoforged.neoforgespi.language.IModInfo mod : file.getMods()) {
            if (id.equals(mod.getModId())) {
                return Optional.of(mod.getVersion().toString());
            }
        }
        return Optional.empty();
    }
    *///?} elif forge {
    /*private static Optional<String> read(String id) {
        //? if >=26.1 {
        net.minecraftforge.fml.loading.moddiscovery.ModFileInfo file = net.minecraftforge.fml.loading.LoadingModList.getModFileById(id);
        //?} else {
        net.minecraftforge.fml.loading.LoadingModList list = net.minecraftforge.fml.loading.FMLLoader.getLoadingModList();
        if (list == null) {
            return Optional.empty();
        }
        net.minecraftforge.fml.loading.moddiscovery.ModFileInfo file = list.getModFileById(id);
        //?}
        if (file == null) {
            return Optional.empty();
        }
        for (net.minecraftforge.forgespi.language.IModInfo mod : file.getMods()) {
            if (id.equals(mod.getModId())) {
                return Optional.of(mod.getVersion().toString());
            }
        }
        return Optional.empty();
    }
    *///?}
}
