package tr.chunkyardimci;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;

public class ChunkYardimci implements ModInitializer {
    @Override
    public void onInitialize() {
        ServerLifecycleEvents.SERVER_STARTED.register(Uretici::sunucuAcildi);
        ServerLifecycleEvents.SERVER_STOPPING.register(Uretici::sunucuKapaniyor);
        ServerTickEvents.START_SERVER_TICK.register(server -> Uretici.tickBasi());
        ServerTickEvents.END_SERVER_TICK.register(Uretici::tickSonu);

        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
            LiteralArgumentBuilder<ServerCommandSource> kok = CommandManager.literal("cy")
                    .requires(src -> src.hasPermissionLevel(2));

            kok.then(CommandManager.literal("baslat")
                    .then(CommandManager.argument("yaricap", IntegerArgumentType.integer(1, 2000))
                            .executes(c -> Uretici.baslat(c.getSource(),
                                    IntegerArgumentType.getInteger(c, "yaricap"), null, null))
                            .then(CommandManager.argument("x", IntegerArgumentType.integer(-30000000, 30000000))
                                    .then(CommandManager.argument("z", IntegerArgumentType.integer(-30000000, 30000000))
                                            .executes(c -> Uretici.baslat(c.getSource(),
                                                    IntegerArgumentType.getInteger(c, "yaricap"),
                                                    IntegerArgumentType.getInteger(c, "x"),
                                                    IntegerArgumentType.getInteger(c, "z")))))));

            kok.then(CommandManager.literal("devam").executes(c -> Uretici.devam(c.getSource())));
            kok.then(CommandManager.literal("dur").executes(c -> Uretici.dur(c.getSource())));
            kok.then(CommandManager.literal("iptal").executes(c -> Uretici.iptal(c.getSource())));
            kok.then(CommandManager.literal("durum").executes(c -> Uretici.durum(c.getSource())));

            for (Mod m : Mod.values()) {
                kok.then(CommandManager.literal(m.anahtar).executes(c -> Uretici.modAyarla(c.getSource(), m)));
            }

            kok.then(CommandManager.literal("uyari")
                    .then(CommandManager.literal("ac").executes(c -> Uretici.uyari(c.getSource(), true)))
                    .then(CommandManager.literal("kapat").executes(c -> Uretici.uyari(c.getSource(), false))));

            dispatcher.register(kok);
        });
    }
              }
