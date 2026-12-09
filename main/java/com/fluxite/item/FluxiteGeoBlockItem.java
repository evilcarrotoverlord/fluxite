package com.fluxite.item;

import com.fluxite.client.renderer.FluxiteGeoBlockItemRenderer;
import com.fluxite.energy.FeFormat;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.Block;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animatable.GeoItem;
import software.bernie.geckolib.animatable.client.GeoRenderProvider;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animatable.instance.SingletonAnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;

import java.util.List;
import java.util.function.Consumer;

/** Block item that renders its GeckoLib geo model in item form (inventory, hand, world), matching
 *  the in-world block entity model. The item model JSON must use the "builtin/entity" parent.
 *
 *  All {@code FluxiteGeoBlockItem}s share ONE renderer class (FluxiteGeoBlockItemRenderer). The
 *  plain constructor needs no per-item tuning: the renderer auto-computes the model AABB from the
 *  baked geometry and maps it into the block cell - the "fluxite lamp" behaviour. Only models that
 *  auto-fit poorly (a long arm/barrel that skews the AABB, or an off-centre origin) pass explicit
 *  display finetuning via the second constructor, so adding new block items never touches the
 *  renderer. */
public class FluxiteGeoBlockItem extends BlockItem implements GeoItem {

    private final AnimatableInstanceCache cache = new SingletonAnimatableInstanceCache(this);
    private final ResourceLocation modelResource;
    private final ResourceLocation textureResource;
    private final ResourceLocation animationResource;
    private final float[] displayBounds;
    private final float displayScaleBoost;
    private final float[] displayOffset;

    public FluxiteGeoBlockItem(Block block, Item.Properties properties, ResourceLocation modelResource,
                               ResourceLocation textureResource, ResourceLocation animationResource) {
        this(block, properties, modelResource, textureResource, animationResource, null, 1.0f, null);
    }

    /** Finetuned constructor: {@code displayBounds} is a manual model-space AABB
     *  {minX,minY,minZ,maxX,maxY,maxZ} that replaces the auto-computed fit (pass null to keep the
     *  auto-fit), and {@code displayScaleBoost} is an extra uniform scale on top of the fit
     *  (1.0f = none). Used for models whose true AABB misrepresents their visible bulk (e.g. the
     *  railgun's barrel makes the auto-AABB ~25 blocks long). */
    public FluxiteGeoBlockItem(Block block, Item.Properties properties, ResourceLocation modelResource,
                               ResourceLocation textureResource, ResourceLocation animationResource,
                               @Nullable float[] displayBounds, float displayScaleBoost) {
        this(block, properties, modelResource, textureResource, animationResource, displayBounds, displayScaleBoost, null);
    }

    /** Full finetuning constructor: same as the 7-arg form plus {@code displayOffset}, a model-space
     *  translation {x,y,z} applied to the rendered item before the display transform, so a +Z offset
     *  pushes the item toward the viewer in a frame and to your right in the right hand (both follow
     *  the model's own Z axis). Pass null for no offset. */
    public FluxiteGeoBlockItem(Block block, Item.Properties properties, ResourceLocation modelResource,
                               ResourceLocation textureResource, ResourceLocation animationResource,
                               @Nullable float[] displayBounds, float displayScaleBoost,
                               @Nullable float[] displayOffset) {
        super(block, properties);
        this.modelResource = modelResource;
        this.textureResource = textureResource;
        this.animationResource = animationResource;
        this.displayBounds = displayBounds;
        this.displayScaleBoost = displayScaleBoost;
        this.displayOffset = displayOffset;
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {}

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        Block block = getBlock();
        if (block instanceof com.fluxite.block.SynapticCapacitorBlock) {
            tooltip.add(Component.literal("Base capacity: " + FeFormat.format(com.fluxite.block.SynapticCapacitorBlockEntity.BASE_CAPACITY) + " FE"));
        } else if (block instanceof com.fluxite.block.InfusedCapacitorBlock) {
            tooltip.add(Component.literal("Base capacity: " + FeFormat.format(com.fluxite.block.InfusedCapacitorBlockEntity.BASE_CAPACITY) + " FE"));
        } else if (block instanceof com.fluxite.block.BaseCapacitorBlock) {
            tooltip.add(Component.literal("Base capacity: " + FeFormat.format(com.fluxite.block.BaseCapacitorBlockEntity.BASE_CAPACITY) + " FE"));
        } else if (block instanceof com.fluxite.block.TransformerBlock) {
            tooltip.add(Component.literal("Adds 20M RF/t base transfer rate"));
            tooltip.add(Component.literal("Used to extract energy from the reciever multistructure"));
        }
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.cache;
    }

    public ResourceLocation getModelResource() {
        return this.modelResource;
    }

    public ResourceLocation getTextureResource() {
        return this.textureResource;
    }

    public ResourceLocation getAnimationResource() {
        return this.animationResource;
    }

    /** Manual display AABB for the renderer, or null to auto-compute it from the baked model. */
    @Nullable
    public float[] getDisplayBounds() {
        return this.displayBounds;
    }

    /** Extra uniform scale the renderer applies on top of the AABB fit (1.0f = none). */
    public float getDisplayScaleBoost() {
        return this.displayScaleBoost;
    }

    /** Model-space display offset {x,y,z}, or null for none. */
    @Nullable
    public float[] getDisplayOffset() {
        return this.displayOffset;
    }

    @Override
    public void createGeoRenderer(Consumer<GeoRenderProvider> consumer) {
        consumer.accept(new GeoRenderProvider() {
            private FluxiteGeoBlockItemRenderer renderer;

            @Override
            public BlockEntityWithoutLevelRenderer getGeoItemRenderer() {
                if (this.renderer == null) {
                    this.renderer = new FluxiteGeoBlockItemRenderer(FluxiteGeoBlockItem.this);
                }
                return this.renderer;
            }
        });
    }
}
