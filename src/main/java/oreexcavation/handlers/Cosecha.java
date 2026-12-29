package oreexcavation.handlers;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CaveVines;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.PitcherCropBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import oreexcavation.core.ExcavationSettings;

import java.util.List;
import java.util.function.Consumer;

/** Cosecha con la R: replantar cultivos, dejar la base de plantas altas, proteger tallos y recoger bayas. */
public final class Cosecha {
    public enum Modo { NORMAL, CULTIVO, BASE, TALLO, BAYA }

    private Cosecha() {
    }

    /** Qué tipo de planta es (respetando los botones de la configuración). */
    public static Modo modo(BlockState s) {
        Block b = s.getBlock();
        if (ExcavationSettings.replantCrops && esCultivo(s)) return Modo.CULTIVO;
        if (ExcavationSettings.keepBase && familiaBase(b) != null) return Modo.BASE;
        if (ExcavationSettings.protectStems && (b == Blocks.MELON_STEM || b == Blocks.ATTACHED_MELON_STEM
                || b == Blocks.PUMPKIN_STEM || b == Blocks.ATTACHED_PUMPKIN_STEM)) return Modo.TALLO;
        if (ExcavationSettings.pickBerries && (b == Blocks.SWEET_BERRY_BUSH || esLiana(b))) return Modo.BAYA;
        return Modo.NORMAL;
    }

    // ---------- Cultivos ----------

    private static boolean esCultivo(BlockState s) {
        Block b = s.getBlock();
        return b instanceof CropBlock || b == Blocks.NETHER_WART || b == Blocks.COCOA
                || b == Blocks.PITCHER_CROP || b == Blocks.TORCHFLOWER;
    }

    /** Mismo cultivo (la planta de antorcha madura es la flor). */
    public static boolean mismoCultivo(BlockState origen, BlockState s) {
        Block a = familiaCultivo(origen.getBlock()), b = familiaCultivo(s.getBlock());
        return a == b;
    }

    private static Block familiaCultivo(Block b) {
        return b == Blocks.TORCHFLOWER ? Blocks.TORCHFLOWER_CROP : b;
    }

    /** ¿Está listo para cosechar? (la flor de antorcha solo cuenta si está sobre tierra de cultivo) */
    public static boolean maduro(ServerLevel level, BlockPos pos, BlockState s) {
        Block b = s.getBlock();
        if (b == Blocks.TORCHFLOWER) return level.getBlockState(pos.below()).is(Blocks.FARMLAND);
        if (b == Blocks.TORCHFLOWER_CROP) return false;
        if (b == Blocks.PITCHER_CROP) {
            return s.getValue(PitcherCropBlock.HALF) == DoubleBlockHalf.LOWER && s.getValue(PitcherCropBlock.AGE) >= PitcherCropBlock.MAX_AGE;
        }
        if (b instanceof CropBlock crop) return crop.isMaxAge(s);
        if (b == Blocks.NETHER_WART) return s.getValue(NetherWartBlock.AGE) >= NetherWartBlock.MAX_AGE;
        if (b == Blocks.COCOA) return s.getValue(CocoaBlock.AGE) >= CocoaBlock.MAX_AGE;
        return false;
    }

    /** La semilla con la que se vuelve a plantar. */
    private static Item semilla(Block b) {
        if (b == Blocks.TORCHFLOWER || b == Blocks.TORCHFLOWER_CROP) return Items.TORCHFLOWER_SEEDS;
        if (b == Blocks.PITCHER_CROP) return Items.PITCHER_POD;
        if (b == Blocks.WHEAT) return Items.WHEAT_SEEDS;
        if (b == Blocks.CARROTS) return Items.CARROT;
        if (b == Blocks.POTATOES) return Items.POTATO;
        if (b == Blocks.BEETROOTS) return Items.BEETROOT_SEEDS;
        if (b == Blocks.NETHER_WART) return Items.NETHER_WART;
        if (b == Blocks.COCOA) return Items.COCOA_BEANS;
        return b.asItem();
    }

    /** Las de antorcha y jarra no sueltan su semilla: se replantan con semillas del inventario. */
    private static boolean semillaDelInventario(Block b) {
        return b == Blocks.TORCHFLOWER || b == Blocks.PITCHER_CROP;
    }

    private static BlockState plantado(BlockState s) {
        Block b = s.getBlock();
        if (b == Blocks.TORCHFLOWER) return Blocks.TORCHFLOWER_CROP.defaultBlockState();
        if (b == Blocks.PITCHER_CROP) return Blocks.PITCHER_CROP.defaultBlockState();
        if (b instanceof CropBlock crop) return crop.getStateForAge(0);
        if (b == Blocks.NETHER_WART) return s.setValue(NetherWartBlock.AGE, 0);
        if (b == Blocks.COCOA) return s.setValue(CocoaBlock.AGE, 0);
        return s;
    }

    /** Cosecha un cultivo maduro y lo vuelve a plantar. Los objetos van a {@code salida}. */
    public static void cosecharCultivo(ServerLevel level, BlockPos pos, BlockState s, ServerPlayer player, Consumer<ItemStack> salida) {
        Block b = s.getBlock();
        List<ItemStack> drops = Block.getDrops(s, level, pos, level.getBlockEntity(pos), player, player.getMainHandItem());
        Item semilla = semilla(b);

        boolean replantar;
        if (semillaDelInventario(b)) {
            replantar = quitarDelInventario(player, semilla);
        } else {
            replantar = quitarDe(drops, semilla) || quitarDelInventario(player, semilla);
        }

        level.levelEvent(2001, pos, Block.getId(s));
        if (b == Blocks.PITCHER_CROP) {
            BlockPos arriba = pos.above();
            if (level.getBlockState(arriba).is(Blocks.PITCHER_CROP)) {
                level.setBlock(arriba, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            }
        }
        level.setBlock(pos, replantar ? plantado(s) : Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        drops.forEach(d -> {
            if (!d.isEmpty()) salida.accept(d);
        });
    }

    private static boolean quitarDe(List<ItemStack> drops, Item item) {
        for (ItemStack d : drops) {
            if (!d.isEmpty() && d.is(item)) {
                d.shrink(1);
                return true;
            }
        }
        return false;
    }

    private static boolean quitarDelInventario(ServerPlayer player, Item item) {
        if (player.isCreative()) return true;
        Inventory inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack st = inv.getItem(i);
            if (!st.isEmpty() && st.is(item)) {
                st.shrink(1);
                return true;
            }
        }
        return false;
    }

    // ---------- Caña, cactus, bambú y algas ----------

    private static Block familiaBase(Block b) {
        if (b == Blocks.SUGAR_CANE) return Blocks.SUGAR_CANE;
        if (b == Blocks.CACTUS) return Blocks.CACTUS;
        if (b == Blocks.BAMBOO || b == Blocks.BAMBOO_SAPLING) return Blocks.BAMBOO;
        if (b == Blocks.KELP || b == Blocks.KELP_PLANT) return Blocks.KELP;
        return null;
    }

    public static boolean mismaBase(BlockState origen, BlockState s) {
        Block f = familiaBase(origen.getBlock());
        return f != null && f == familiaBase(s.getBlock());
    }

    /** ¿Es el bloque de hasta abajo? (el de abajo ya no es de la misma planta) */
    public static boolean esBase(ServerLevel level, BlockPos pos, BlockState s) {
        Block f = familiaBase(s.getBlock());
        return f != null && familiaBase(level.getBlockState(pos.below()).getBlock()) != f;
    }

    // ---------- Bayas ----------

    private static boolean esLiana(Block b) {
        return b == Blocks.CAVE_VINES || b == Blocks.CAVE_VINES_PLANT;
    }

    public static boolean mismaBaya(BlockState origen, BlockState s) {
        Block a = origen.getBlock(), b = s.getBlock();
        return a == b || esLiana(a) && esLiana(b);
    }

    public static boolean tieneBayas(BlockState s) {
        if (s.is(Blocks.SWEET_BERRY_BUSH)) return s.getValue(SweetBerryBushBlock.AGE) > 1;
        return esLiana(s.getBlock()) && CaveVines.hasGlowBerries(s);
    }

    /** Recoge las bayas sin romper la planta (como al darle clic derecho). */
    public static void recogerBayas(ServerLevel level, BlockPos pos, BlockState s, Consumer<ItemStack> salida) {
        if (s.is(Blocks.SWEET_BERRY_BUSH)) {
            int edad = s.getValue(SweetBerryBushBlock.AGE);
            int n = 1 + level.getRandom().nextInt(2) + (edad == SweetBerryBushBlock.MAX_AGE ? 1 : 0);
            salida.accept(new ItemStack(Items.SWEET_BERRIES, n));
            level.playSound(null, pos, SoundEvents.SWEET_BERRY_BUSH_PICK_BERRIES, SoundSource.BLOCKS, 1.0F, 0.8F + level.getRandom().nextFloat() * 0.4F);
            level.setBlock(pos, s.setValue(SweetBerryBushBlock.AGE, 1), Block.UPDATE_CLIENTS);
        } else {
            salida.accept(new ItemStack(Items.GLOW_BERRIES, 1));
            level.playSound(null, pos, SoundEvents.CAVE_VINES_PICK_BERRIES, SoundSource.BLOCKS, 1.0F, 0.8F + level.getRandom().nextFloat() * 0.4F);
            level.setBlock(pos, s.setValue(CaveVines.BERRIES, false), Block.UPDATE_CLIENTS);
        }
    }
}
