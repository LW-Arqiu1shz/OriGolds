package cn.arqiuowo.origolds;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

/**
 * 客户端入口（专用服务端不会加载此类）。
 *
 * <ul>
 *   <li>在 NeoForge 的模组列表里为本模组注册「配置」按钮，使用 NeoForge 自带的 {@link ConfigurationScreen}
 *       展示 {@link OrigoldsConfig} 里的客户端配置，保存后立即生效。</li>
 *   <li>模组列表里的名称由内嵌的阿秋模组核心（arqiucore）按当前语言显示，简介沿用 NeoForge 默认的
 *       {@code neoforge.screen.mods.info.description.<modid>} 翻译键。</li>
 * </ul>
 */
@Mod(value = OriGolds.MOD_ID, dist = Dist.CLIENT)
public final class OriGoldsClient {

    public OriGoldsClient(ModContainer modContainer) {
        modContainer.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
    }
}