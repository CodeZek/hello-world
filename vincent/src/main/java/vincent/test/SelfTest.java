package vincent.test;

import net.minecraftforge.common.MinecraftForge;

/** Only present in the development environment; the released jar leaves this package out. */
public final class SelfTest {
    public static void start(String name) { MinecraftForge.EVENT_BUS.register(new vincent.TestHook(name)); }
}
