package com.example.doublechestesp;

import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.block.entity.BedBlockEntity;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.EnchantingTableBlockEntity;
import net.minecraft.block.entity.EnderChestBlockEntity;
import net.minecraft.block.entity.LockableContainerBlockEntity;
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
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.chunk.WorldChunk;
import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class BaseFinder {
    private static final int RANGE_CHUNKS = 12;
    private static final int MIN_BLOCKS = 3;

    private static boolean enabled = true;
    private static KeyBinding key;
    private static volatile List<Box> boxes = new ArrayList<>();
    private static final Set<Long> reported = new HashSet<>();

    public static void init() {
        key = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.doublechestesp.basefinder", InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_K, "category.doublechestesp"));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (key.wasPressed()) {
                enabled = !enabled;
                if (client.player != null) {
                    client.player.sendMessage(Text.literal("BaseFinder: " + (enabled ? "ON" : "OFF")), true);
                }
            }
            if (client.world == null || client.player == null) {
                boxes = new ArrayList<>();
                reported.clear();
                return;
            }
            if (!enabled) {
                boxes = new ArrayList<>();
                return;
            }
            if (client.world.getTime() % 20 == 0) {
                scan(client);
            }
        });

        WorldRenderEvents.LAST.register(BaseFinder::render);
    }

    private static boolean isPlayerStuff(BlockEntity be) {
        return be instanceof LockableContainerBlockEntity
                || be instanceof EnderChestBlockEntity
                || be instanceof BedBlockEntity
                || be instanceof EnchantingTableBlockEntity;
    }

    private static void scan(MinecraftClient client) {
        List<Box> found = new ArrayList<>();
        ChunkPos cp = client.player.getChunkPos();
        for (int dx = -RANGE_CHUNKS; dx <= RANGE_CHUNKS; dx++) {
            for (int dz = -RANGE_CHUNKS; dz <= RANGE_CHUNKS; dz++) {
                WorldChunk chunk = client.world.getChunkManager().getWorldChunk(cp.x + dx, cp.z + dz);
                if (chunk == null) continue;
                int count = 0;
                int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
                int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
                for (BlockEntity be : new ArrayList<>(chunk.getBlockEntities().values())) {
                    if (!isPlayerStuff(be)) continue;
                    BlockPos p = be.getPos();
                    count++;
                    minX = Math.min(minX, p.getX());
                    minY = Math.min(minY, p.getY());
                    minZ = Math.min(minZ, p.getZ());
                    maxX = Math.max(maxX, p.getX());
                    maxY = Math.max(maxY, p.getY());
                    maxZ = Math.max(maxZ, p.getZ());
                }
                if (count < MIN_BLOCKS) continue;
                found.add(new Box(minX, minY, minZ, maxX + 1, maxY + 1, maxZ + 1).expand(0.5));
                long id = ChunkPos.toLong(cp.x + dx, cp.z + dz);
                if (reported.add(id)) {
                    client.player.sendMessage(Text.literal("Возможная база: X " + minX + " Y " + minY
                            + " Z " + minZ + " (объектов: " + count + ")"), false);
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
        Matrix4f m = matrices.peek().getPositionMatrix();

        RenderSystem.disableDepthTest();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorProgram);
        RenderSystem.lineWidth(2.0f);

        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        buf.begin(VertexFormat.DrawMode.DEBUG_LINES, VertexFormats.POSITION_COLOR);
        for (Box b : list) {
            drawBox(buf, m, b);
        }
        tess.draw();

        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();
        matrices.pop();
    }

    private static void line(BufferBuilder buf, Matrix4f m, double x1, double y1, double z1, double x2, double y2, double z2) {
        buf.vertex(m, (float) x1, (float) y1, (float) z1).color(1.0f, 0.1f, 0.1f, 1.0f).next();
        buf.vertex(m, (float) x2, (float) y2, (float) z2).color(1.0f, 0.1f, 0.1f, 1.0f).next();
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
