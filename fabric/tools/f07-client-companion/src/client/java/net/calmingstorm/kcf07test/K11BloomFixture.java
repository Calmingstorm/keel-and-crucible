package net.calmingstorm.kcf07test;

import com.gregtechceu.gtceu.fabric.client.render.bloom.GTBloom;

import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.minecraft.client.GraphicsStatus;
import net.minecraft.network.chat.Component;

import org.slf4j.LoggerFactory;

final class K11BloomFixture {

    static void install() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registry) -> {
            var command = ClientCommandManager.literal("k11graphics");
            for (var mode : new GraphicsStatus[]{ GraphicsStatus.FANCY, GraphicsStatus.FABULOUS }) {
                var option = ClientCommandManager.literal(mode.name().toLowerCase(java.util.Locale.ROOT));
                for (var bloom : GTBloom.Mode.values()) {
                    option.then(ClientCommandManager.literal(bloom.name().toLowerCase(java.util.Locale.ROOT))
                            .executes(ctx -> {
                                var client = ctx.getSource().getClient();
                                var options = client.options;
                                if (options.graphicsMode().get() != mode) {
                                    options.graphicsMode().set(mode);
                                    client.levelRenderer.allChanged();
                                }
                                options.gamma().set(0.5);
                                GTBloom.configure(bloom, true);
                                LoggerFactory.getLogger("kc-k11").info("K11 graphics {} bloom {}", options.graphicsMode().get().name(), bloom);
                                ctx.getSource().sendFeedback(Component.literal("K11 graphics " + mode + " bloom " + bloom));
                                return 1;
                            }));
                }
                command.then(option);
            }
            dispatcher.register(command);
        });
    }
}
