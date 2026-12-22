package betterminecraft.mixin;

import com.mojang.brigadier.CommandDispatcher;
import betterminecraft.shop.ShopCommands;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//? if >=26.4 {
import net.minecraft.commands.CommandBuildContext;
//?} else {
/*import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Shadow;
*///?}

/** Registers the commands without needing Fabric API. */
@Mixin(Commands.class)
abstract class CommandsMixin {
    //? if >=26.4 {
    @Inject(method = "registerVanillaCommands", at = @At("RETURN"))
    private static void betterMinecraftMod$register(CommandDispatcher<CommandSourceStack> dispatcher,
            Commands.CommandSelection selection, CommandBuildContext context, CallbackInfo ci) {
        ShopCommands.register(dispatcher);
    }
    //?} else {
    /*@Shadow
    @Final
    private CommandDispatcher<CommandSourceStack> dispatcher;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void betterMinecraftMod$register(CallbackInfo ci) {
        ShopCommands.register(dispatcher);
    }
    *///?}
}
