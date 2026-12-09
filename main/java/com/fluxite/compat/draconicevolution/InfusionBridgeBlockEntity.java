package com.fluxite.compat.draconicevolution;

import com.brandon3055.draconicevolution.blocks.reactor.tileentity.TileReactorCore;
import com.brandon3055.draconicevolution.blocks.reactor.tileentity.TileReactorStabilizer;
import com.brandon3055.draconicevolution.init.DEContent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import software.bernie.geckolib.animatable.GeoBlockEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * The Infusion Bridge. The intake face accepts awakened draconium, the opposite face hands out the
 * matching chaos fragment. A single atomic exchange handles each injected item: the reactor must
 * be RUNNING and already hold that much chaos, the equivalent fragment is pushed straight into the
 * output neighbour (nugget -> Tiny, ingot -> Small, block -> Large probe item, matching DE's own
 * naming), the reactor's chaos is reduced by the fuel's value, and only then is the fuel accepted
 * (credited to the reactor's reactableFuel). The RUNNING requirement is what stops a dead reactor
 * being farmed: a cold or stopped core keeps leftover convertedFuel, so without it you could feed
 * endless draconium to a reactor producing nothing and collect a fragment for every item. If the
 * reactor lacks the chaos or the output can't take the fragment right now, the item is refused
 * untouched.
 */
public class InfusionBridgeBlockEntity extends BlockEntity implements GeoBlockEntity {

    private static final int VALUE_BLOCK = 1296;
    private static final int VALUE_INGOT = 144;
    private static final int VALUE_NUGGET = 16;

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    private TileReactorCore cachedCore;
    private long cachedCoreTick = -1L;

    private final IItemHandler intakeHandler = new IntakeHandler();

    public InfusionBridgeBlockEntity(BlockPos pos, BlockState blockState) {
        super(DraconicEvolutionCompat.INFUSION_BRIDGE_BE.get(), pos, blockState);
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }

    public IItemHandler intakeHandler() {
        return intakeHandler;
    }

    /** The world face the intake sits on for the block's current mount. The intake is the model's
     *  own east face carried through the same mount rotation the renderer applies, so it always
     *  lands on one side of the bridge with the output directly opposite. */
    public Direction intakeDirection() {
        return rotated(Direction.EAST);
    }

    public Direction outputDirection() {
        return rotated(Direction.WEST);
    }

    private Direction rotated(Direction modelDir) {
        BlockState state = getBlockState();
        Quaternionf rotation = InfusionBridgeBlock.mountRotation(
                state.getValue(InfusionBridgeBlock.FACING),
                state.getValue(InfusionBridgeBlock.ATTACH_FACE),
                state.getValue(InfusionBridgeBlock.BASE));
        Vector3f result = new Vector3f(modelDir.getStepX(), modelDir.getStepY(), modelDir.getStepZ()).rotate(rotation);
        if (result.x > 0.5f) return Direction.EAST;
        if (result.x < -0.5f) return Direction.WEST;
        if (result.y > 0.5f) return Direction.UP;
        if (result.y < -0.5f) return Direction.DOWN;
        if (result.z > 0.5f) return Direction.SOUTH;
        return Direction.NORTH;
    }

    /** The reactor core this bridge feeds, found through whichever adjacent cell holds the
     *  stabilizer it clings to, and cached once per tick. Null when no stabilizer or valid bound
     *  reactor is in range. */
    public TileReactorCore core() {
        if (level == null) return null;
        if (level.getGameTime() != cachedCoreTick) {
            cachedCoreTick = level.getGameTime();
            cachedCore = null;
            for (Direction direction : Direction.values()) {
                if (level.getBlockEntity(worldPosition.relative(direction)) instanceof TileReactorStabilizer stabilizer) {
                    cachedCore = stabilizer.tryGetCore();
                    break;
                }
            }
        }
        return cachedCore;
    }

    private static int fuelValue(ItemStack stack) {
        Item item = stack.getItem();
        if (item == DEContent.AWAKENED_DRACONIUM_BLOCK.get().asItem()) return VALUE_BLOCK;
        if (item == DEContent.INGOT_DRACONIUM_AWAKENED.get()) return VALUE_INGOT;
        if (item == DEContent.NUGGET_DRACONIUM_AWAKENED.get()) return VALUE_NUGGET;
        return 0;
    }

    /** The fragment handed back for a fuel unit. DE's lang names the items this way:
     *  small_chaos_frag = "Tiny Chaos Fragment", medium_chaos_frag = "Small Chaos Fragment",
     *  large_chaos_frag = "Large Chaos Fragment". */
    private static ItemStack fragmentFor(int value) {
        return switch (value) {
            case VALUE_BLOCK -> new ItemStack(DEContent.CHAOS_FRAG_LARGE.get());
            case VALUE_INGOT -> new ItemStack(DEContent.CHAOS_FRAG_MEDIUM.get());
            case VALUE_NUGGET -> new ItemStack(DEContent.CHAOS_FRAG_SMALL.get());
            default -> ItemStack.EMPTY;
        };
    }

    /** Intake face: awakened draconium only, one acceptable item per interaction. The whole swap is
     *  one atomic act - check the reactor holds the chaos, hand the matching fragment to the output
     *  neighbour, reduce the reactor's chaos by the fuel's value, then accept the fuel - so an
     *  incomplete transaction never leaves fuel or chaos unaccounted for. */
    private class IntakeHandler implements IItemHandler {
        @Override
        public int getSlots() {
            return 1;
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return ItemStack.EMPTY;
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            if (stack.isEmpty()) return ItemStack.EMPTY;
            int value = fuelValue(stack);
            if (value == 0) return stack;
            // Resolved once and reused below, so the core we verified is the core we debit.
            TileReactorCore core = coreIfEjectable(value);
            if (core == null) return stack;

            // The output side has to be resolved and checked on BOTH paths. Returning early on
            // simulate - as this used to - told a hopper "yes, I'll take it" even when the output
            // face is blocked or has no room for the fragment, so pipes kept feeding fuel in that
            // the real insert would have refused. A simulate that can't be honoured has to say no.
            IItemHandler target = level.getCapability(Capabilities.ItemHandler.BLOCK,
                    worldPosition.relative(outputDirection()), outputDirection().getOpposite());
            if (target == null) return stack;
            ItemStack fragment = fragmentFor(value);
            if (!target.insertItem(0, fragment, true).isEmpty()) return stack;
            if (simulate) return stack.copyWithCount(stack.getCount() - 1);

            target.insertItem(0, fragment, false);
            core.convertedFuel.subtract(value);
            core.reactableFuel.add(value);
            core.setChanged();
            setChanged();
            return stack.copyWithCount(stack.getCount() - 1);
        }

/** True when the reactor can actually eject the fragment this injection owes.
     *
     *  <p>Acceptance is exactly this: enough chaos on hand to pay the item out. If the reactor
     *  cannot eject the fragment, the fuel is refused untouched - there is no other space test,
     *  because "space" here means ejectable chaos, not a tank level.
     *
     *  <p>The RUNNING check is what stops the bridge being a chaos faucet: a cold, stopped or
     *  still-warming-up reactor keeps whatever convertedFuel was left behind from its last
     *  run, so without it you could feed a dead reactor endless draconium and collect a
     *  fragment for every item even though nothing was being produced. Only a live reactor
     *  converts its fuel back into chaos, so only a live reactor may pay out.
     *
     *  <p>Reads the core ONCE and hands back the same instance the caller will debit, so the
     *  chaos checked here and the chaos spent in insertItem can never come from two different
     *  cores (the bridge caches its core handle; a rebuilt or broken reactor invalidates it). */
    private TileReactorCore coreIfEjectable(int value) {
        TileReactorCore core = core();
        if (core == null) return null;
        if (core.reactorState.get() != TileReactorCore.ReactorState.RUNNING) return null;
        double chaos = core.convertedFuel.get();
        if (!Double.isFinite(chaos) || chaos < value) return null;
        return core;
    }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            return ItemStack.EMPTY;
        }

        @Override
        public int getSlotLimit(int slot) {
            return 1;
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return fuelValue(stack) != 0;
        }
    }
}