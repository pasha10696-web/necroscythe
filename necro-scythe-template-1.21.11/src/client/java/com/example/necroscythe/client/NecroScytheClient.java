package com.example.necroscythe;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.item.ItemRenderer;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public class NecroScytheClient implements ClientModInitializer {

    // Список активных анимаций косы
    private static final List<ScytheAnimation> ACTIVE_SCYTHES = new ArrayList<>();
    // Запоминаем уже мертвых игроков, чтобы коса не спавнилась каждый тик
    private static final Set<UUID> DEAD_PLAYERS = new HashSet<>();

    @Override
    public void onInitializeClient() {
        // 1. Отслеживание смерти игроков каждый тик (20 раз в секунду)
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.world == null || client.player == null) return;

            for (PlayerEntity player : client.world.getPlayers()) {
                // Игнорируем самого себя (убери эту строку, если хочешь косу и при своей смерти)
                if (player == client.player) continue;

                if (player.getHealth() <= 0 || player.isDead()) {
                    if (!DEAD_PLAYERS.contains(player.getUuid())) {
                        DEAD_PLAYERS.add(player.getUuid());
                        spawnScytheEffect(client, player.getPos());
                    }
                } else {
                    // Если игрок возродился, убираем из списка
                    DEAD_PLAYERS.remove(player.getUuid());
                }
            }

            // Обновляем таймеры всех падающих кос
            Iterator<ScytheAnimation> iterator = ACTIVE_SCYTHES.iterator();
            while (iterator.hasNext()) {
                ScytheAnimation anim = iterator.next();
                anim.ticks++;
                if (anim.ticks >= anim.maxTicks) {
                    iterator.remove();
                }
            }
        });

        // 2. Отрисовка самой косы в 3D-мире
        WorldRenderEvents.AFTER_ENTITIES.register(context -> {
            if (ACTIVE_SCYTHES.isEmpty()) return;

            MinecraftClient client = MinecraftClient.getInstance();
            ItemRenderer itemRenderer = client.getItemRenderer();
            MatrixStack matrices = context.matrixStack();
            VertexConsumerProvider consumers = context.consumers();
            Vec3d cameraPos = context.camera().getPos();

            if (matrices == null || consumers == null) return;

            for (ScytheAnimation anim : ACTIVE_SCYTHES) {
                renderScythe(matrices, consumers, itemRenderer, anim, cameraPos, context.tickCounter().getTickDelta(true));
            }
        });
    }

    private void spawnScytheEffect(MinecraftClient client, Vec3d pos) {
        // Добавляем анимацию на 30 тиков (1.5 секунды)
        ACTIVE_SCYTHES.add(new ScytheAnimation(pos, 30));

        // Проигрываем тяжелый звук удара и звон (имитация ульты Некрофоса)
        client.world.playSound(
                pos.x, pos.y, pos.z,
                SoundEvents.ENTITY_WITHER_SPAWN,
                SoundCategory.PLAYERS,
                0.7f, 1.4f, false
        );

        // Спавним зеленые/изумрудные частицы вокруг жертвы
        for (int i = 0; i < 35; i++) {
            double offsetX = (client.world.random.nextDouble() - 0.5) * 1.5;
            double offsetY = client.world.random.nextDouble() * 2.5;
            double offsetZ = (client.world.random.nextDouble() - 0.5) * 1.5;
            client.world.addParticle(
                    ParticleTypes.HAPPY_VILLAGER, // Зеленые частицы
                    pos.x + offsetX, pos.y + offsetY, pos.z + offsetZ,
                    0, 0.05, 0
            );
        }
    }

    private void renderScythe(MatrixStack matrices, VertexConsumerProvider consumers, ItemRenderer itemRenderer, ScytheAnimation anim, Vec3d cameraPos, float tickDelta) {
        matrices.push();

        // Плавный прогресс от 0.0 до 1.0
        float progress = (anim.ticks + tickDelta) / anim.maxTicks;

        // Коса падает с высоты +4 блока до земли и делает замах
        double yOffset = Math.max(0.2, 4.0 * (1.0 - Math.pow(progress, 0.5)));

        // Смещаем координаты относительно камеры игрока
        matrices.translate(
                anim.pos.x - cameraPos.x,
                anim.pos.y + yOffset - cameraPos.y,
                anim.pos.z - cameraPos.z
        );

        // Увеличиваем размер предмета в 3.5 раза, чтобы выглядело как огромная коса
        matrices.scale(3.5f, 3.5f, 3.5f);

        // Анимация разрубающего замаха сверху вниз
        float swingAngle = -45f + (progress * 110f);
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(swingAngle));

        // В качестве модели берем незеритовую мотыгу (похожа на косу).
        // Если сделаешь свою 3D-модель косы в ресурспаке, можно привязать её через CustomModelData!
        ItemStack scytheItem = new ItemStack(Items.NETHERITE_HOE);

        itemRenderer.renderItem(
                scytheItem,
                ModelTransformationMode.FIXED,
                15728880, // Максимальная яркость (светится в темноте)
                OverlayTexture.DEFAULT_UV,
                matrices,
                consumers,
                MinecraftClient.getInstance().world,
                0
        );

        matrices.pop();
    }

    // Вспомогательный класс для хранения данных о конкретной косе
    private static class ScytheAnimation {
        final Vec3d pos;
        final int maxTicks;
        int ticks = 0;

        ScytheAnimation(Vec3d pos, int maxTicks) {
            this.pos = pos;
            this.maxTicks = maxTicks;
        }
    }
}
