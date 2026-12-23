package dev.court;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.*;
import net.minecraft.client.model.*;
import net.minecraft.client.model.geom.*;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.npc.*;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = Court.ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class Regalia {
  private static final ResourceLocation FABRIC =
      new ResourceLocation(Court.ID, "textures/entity/regalia.png");

  private static CubeListBuilder box(
      CubeListBuilder b, int shade, float x, float y, float z, int w, int h, int depth) {
    return b.texOffs(shade % 2 * 64, shade / 2 * 32).addBox(x, y, z, w, h, depth);
  }

  static ModelPart bake(CubeListBuilder b) {
    var mesh = new MeshDefinition();
    mesh.getRoot().addOrReplaceChild("uniform", b, PartPose.ZERO);
    return LayerDefinition.create(mesh, 128, 128).bakeRoot();
  }

  static ModelPart cap(int color) {
    var b = CubeListBuilder.create();
    box(b, 0, -5, -10.9f, -5, 10, 3, 10);
    box(b, color, -5.5f, -12, -5.5f, 11, 3, 11);
    box(b, 0, -5, -8.7f, -7, 10, 1, 3);
    box(b, 2, -1, -11, -5.8f, 2, 2, 1);
    return bake(b);
  }

  static ModelPart wig() {
    var b = CubeListBuilder.create();
    box(b, 1, -5, -11, -5, 10, 3, 10);
    for (int i = 0; i < 4; i++)
      for (int x : new int[] {-6, 4}) box(b, 1, x, -8 + i * 2, -3 + (i % 2), 2, 2, 8);
    box(b, 1, -4, -8, 4, 8, 9, 2);
    return bake(b);
  }

  static ModelPart robe(int c) {
    var b = CubeListBuilder.create();
    box(b, c, -5, 0, -4, 10, 13, 8);
    box(b, c, -5, 13, -4, 10, 5, 8);
    box(b, 0, -5, 11, -4.1f, 10, 2, 8);
    box(b, 2, -1, 11, -4.3f, 2, 2, 1);
    if (c == 6) {
      for (int y = 1; y < 18; y += 4) box(b, 1, -5, y, -4.1f, 10, 2, 8);
    } else {
      for (int x : new int[] {-4, 3}) box(b, 2, x, 0, -4.2f, 1, 17, 1);
      box(b, 1, -2, .1f, -4.4f, 4, 3, 1);
      box(b, 2, -1, 3, -4.7f, 2, 2, 1);
    }
    return bake(b);
  }

  private static void draw(
      PoseStack pose, MultiBufferSource buf, int light, ModelPart parent, ModelPart part) {
    if (part == null) return;
    pose.pushPose();
    parent.translateAndRotate(pose);
    part.render(
        pose,
        buf.getBuffer(RenderType.entityCutoutNoCull(FABRIC)),
        light,
        OverlayTexture.NO_OVERLAY);
    pose.popPose();
  }

  @SubscribeEvent
  public static void layers(EntityRenderersEvent.AddLayers event) {
    VillagerRenderer villager = event.getRenderer(EntityType.VILLAGER);
    if (villager != null) villager.addLayer(new Clothes(villager));
    IronGolemRenderer golem = event.getRenderer(EntityType.IRON_GOLEM);
    if (golem != null) golem.addLayer(new Guard(golem));
  }

  static class Clothes extends RenderLayer<Villager, VillagerModel<Villager>> {
    final Map<String, ModelPart> coats =
        Map.of(
            "judge",
            robe(0),
            "counsel",
            robe(5),
            "prosecutor",
            robe(4),
            "mayor",
            robe(3),
            "inmate",
            robe(6));
    final Map<String, ModelPart> hats =
        Map.of("judge", wig(), "counsel", cap(5), "prosecutor", cap(4), "mayor", cap(3));

    Clothes(VillagerRenderer renderer) {
      super(renderer);
    }

    public void render(
        PoseStack pose,
        MultiBufferSource buf,
        int light,
        Villager v,
        float a,
        float b,
        float c,
        float d,
        float e,
        float f) {
      if (!v.isNoAi() || v.isInvisible() || v.isBaby()) return;
      String id = Actors.role(v);
      draw(pose, buf, light, getParentModel().root().getChild("body"), coats.get(id));
      draw(pose, buf, light, getParentModel().getHead(), hats.get(id));
    }
  }

  static class Guard extends RenderLayer<IronGolem, IronGolemModel<IronGolem>> {
    final ModelPart cap = cap(3);
    final ModelPart chest =
        bake(
            box(
                box(
                    box(CubeListBuilder.create(), 3, -10, -1.5f, -6.2f, 20, 11, 12),
                    2,
                    -10,
                    7,
                    -6.4f,
                    20,
                    1,
                    12),
                2,
                4,
                1,
                -6.6f,
                3,
                3,
                1));

    Guard(IronGolemRenderer r) {
      super(r);
    }

    public void render(
        PoseStack pose,
        MultiBufferSource buf,
        int light,
        IronGolem v,
        float a,
        float b,
        float c,
        float d,
        float e,
        float f) {
      if (v.isInvisible()
          || !v.hasCustomName()
          || !Set.of("Надзиратель", "Пристав").contains(v.getName().getString())) return;
      draw(pose, buf, light, getParentModel().root().getChild("body"), chest);
      draw(pose, buf, light, getParentModel().root().getChild("head"), cap);
    }
  }
}
