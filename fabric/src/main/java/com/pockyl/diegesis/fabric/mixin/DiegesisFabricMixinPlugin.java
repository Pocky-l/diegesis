package com.pockyl.diegesis.fabric.mixin;

import net.fabricmc.loader.api.FabricLoader;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Set;

public final class DiegesisFabricMixinPlugin implements IMixinConfigPlugin {
    @Override
    public void onLoad(String mixinPackage) {}

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        if (mixinClassName.endsWith("FocusScreenControlifyMixin")) {
            return FabricLoader.getInstance().isModLoaded("controlify")
                    && hasResource("dev/isxander/controlify/api/vmousesnapping/ISnapBehaviour.class")
                    && hasResource("dev/isxander/controlify/screenop/ScreenProcessorFactory.class");
        }
        return true;
    }

    private static boolean hasResource(String path) {
        ClassLoader loader = DiegesisFabricMixinPlugin.class.getClassLoader();
        return loader != null && loader.getResource(path) != null;
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {}

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinPackage, IMixinInfo mixinInfo) {}

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinPackage, IMixinInfo mixinInfo) {}
}
