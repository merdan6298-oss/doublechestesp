package com.example.doublechestesp;

import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.block.BlockState;
import net.minecraft.block.ChestBlock;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.block.enums.ChestType;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.InputUtil;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.text.Text;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.chunk.WorldChunk;
import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

public class DoubleChestEsp implements ClientModInitializer {
    private static final int RANGE_CHUNKS = 8;
    private static final float R = 1.0f, G = 0.65f, B = 0.0f, A = 1.0f;

    private static boolean enabled = true;
    private static KeyBinding toggleKey;
    private static volatile List<Box> boxes = new ArrayList<>();

    @Override
    public void onInitializeClient() {
        toggleKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.doublechestesp.toggle", InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_J, "category.doublechestesp"));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (toggleKey.wasPressed()) {
                enabled = !enabled;
                if (client.player != null) {
                    client.player.sendMessage(Text.literal("DoubleChestESP: " + (enabled ? "ON" : "OFF")), true);
                }
            }
            if (!enabled || client.world == null || client.player == null) {
                boxes = new ArrayList<>();
                return;
            }
            if (client.world.getTime() % 10 == 0) {
                scan(client);
            }
        });

        WorldRenderEvents.LAST.register(DoubleChestEsp::render);
        BaseFinder.init();
    }

    private static void scan(MinecraftClient client) {
        List<Box> found = new ArrayList<>();
        ChunkPos cp = client.player.getChunkPos();
        for (int dx = -RANGE_CHUNKS; dx <= RANGE_CHUNKS; dx++) {
            for (int dz = -RANGE_CHUNKS; dz <= RANGE_CHUNKS; dz++) {
                WorldChunk chunk = client.world.getChunkManager().getWorldChunk(cp.x + dx, cp.z + dz);
                if (chunk == null) continue;
                for (BlockEntity be : new ArrayList<>(chunk.getBlockEntities().values())) {
                    if (!(be instanceof ChestBlockEntity)) continue;
                    BlockState state = be.getCachedState();
                    if (!(state.getBlock() instanceof ChestBlock)) continue;
                    if (!state.contains(ChestBlock.CHEST_TYPE)) continue;
                    if (state.get(ChestBlock.CHEST_TYPE) != ChestType.LEFT) continue;
                    BlockPos pos = be.getPos();
                    BlockPos other = pos.offset(ChestBlock.getFacing(state));
                    found.add(new Box(pos).union(new Box(other)));
                }
            }
        }
        boxes = found;
    }

    private static void render(WorldRenderContext ctx) {
        List<Box> list = boxes;
        if (!enabled || list.isEmpty()) return;

        MatrixStack matrices = ctx.matrixStack();
        Vec3d cam = ctx.camera().getPos();
        matrices.push();
        matrices.translate(-cam.x, -cam.y, -cam.z);
        Matrix4f mat = matrices.peek().getPositionMatrix();

        RenderSystem.disableDepthTest();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorProgram);
        RenderSystem.lineWidth(2.0f);

        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        buf.begin(VertexFormat.DrawMode.DEBUG_LINES, VertexFormats.POSITION_COLOR);
        for (Box b : list) {
            drawBox(buf, mat, b);
        }
        tess.draw();

        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();
        matrices.pop();
    }

    private static void line(BufferBuilder buf, Matrix4f m, double x1, double y1, double z1, double x2, double y2, double z2) {
        buf.vertex(m, (float) x1, (float) y1, (float) z1).color(R, G, B, A).next();
        buf.vertex(m, (float) x2, (float) y2, (float) z2).color(R, G, B, A).next();
    }

    private static void drawBox(BufferBuilder buf, Matrix4f m, Box b) {
        double x1 = b.minX, y1 = b.minY, z1 = b.minZ, x2 = b.maxX, y2 = b.maxY, z2 = b.maxZ;
        line(buf, m, x1, y1, z1, x2, y1, z1);
        line(buf, m, x2, y1, z1, x2, y1, z2);
        line(buf, m, x2, y1, z2, x1, y1, z2);
        line(buf, m, x1, y1, z2, x1, y1, z1);
        line(buf, m, x1, y2, z1, x2, y2, z1);
        line(buf, m, x2, y2, z1, x2, y2, z2);
        line(buf, m, x2, y2, z2, x1, y2, z2);
        line(buf, m, x1, y2, z2, x1, y2, z1);
        line(buf, m, x1, y1, z1, x1, y2, z1);
        line(buf, m, x2, y1, z1, x2, y2, z1);
        line(buf, m, x2, y1, z2, x2, y2, z2);
        line(buf, m, x1, y1, z2, x1, y2, z2);
    }
}
