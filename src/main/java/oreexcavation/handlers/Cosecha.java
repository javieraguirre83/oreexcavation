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
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import oreexcavation.core.ExcavationSettings;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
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
        if (b == Blocks.TWISTING_VINES || b == Blocks.TWISTING_VINES_PLANT) return Blocks.TWISTING_VINES;
        if (b == Blocks.WEEPING_VINES || b == Blocks.WEEPING_VINES_PLANT) return Blocks.WEEPING_VINES;
        if (b == Blocks.BIG_DRIPLEAF || b == Blocks.BIG_DRIPLEAF_STEM) return Blocks.BIG_DRIPLEAF;
        return null;
    }

    public static boolean esHojaGoteo(BlockState s) {
        return familiaBase(s.getBlock()) == Blocks.BIG_DRIPLEAF;
    }

    /**
     * Hoja goteo grande: quita todo lo de arriba sin que se caiga la base, y la base queda como hoja.
     * @return las posiciones que se revisaron (toda la columna)
     */
    public static List<BlockPos> cosecharHojaGoteo(ServerLevel level, BlockPos pos, ServerPlayer player, Consumer<ItemStack> salida) {
        BlockPos base = pos;
        while (esHojaGoteo(level.getBlockState(base.below()))) base = base.below();
        List<BlockPos> columna = new ArrayList<>();
        columna.add(base);
        List<BlockPos> arriba = new ArrayList<>();
        for (BlockPos p = base.above(); esHojaGoteo(level.getBlockState(p)); p = p.above()) arriba.add(p);
        for (int i = arriba.size() - 1; i >= 0; i--) {
            BlockPos p = arriba.get(i);
            BlockState st = level.getBlockState(p);
            Block.getDrops(st, level, p, null, player, player.getMainHandItem()).forEach(d -> {
                if (!d.isEmpty()) salida.accept(d);
            });
            level.levelEvent(2001, p, Block.getId(st));
            boolean agua = st.hasProperty(BlockStateProperties.WATERLOGGED) && st.getValue(BlockStateProperties.WATERLOGGED);
            level.setBlock(p, agua ? Blocks.WATER.defaultBlockState() : Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            columna.add(p);
        }
        BlockState b = level.getBlockState(base);
        if (!arriba.isEmpty() && b.is(Blocks.BIG_DRIPLEAF_STEM)) {
            level.setBlock(base, Blocks.BIG_DRIPLEAF.defaultBlockState()
                    .setValue(BlockStateProperties.HORIZONTAL_FACING, b.getValue(BlockStateProperties.HORIZONTAL_FACING))
                    .setValue(BlockStateProperties.WATERLOGGED, b.getValue(BlockStateProperties.WATERLOGGED)), Block.UPDATE_ALL);
        }
        return columna;
    }

    public static boolean mismaBase(BlockState origen, BlockState s) {
        Block f = familiaBase(origen.getBlock());
        return f != null && f == familiaBase(s.getBlock());
    }

    /** ¿Es el bloque de hasta abajo? (el de abajo ya no es de la misma planta) */
    public static boolean esBase(ServerLevel level, BlockPos pos, BlockState s) {
        Block f = familiaBase(s.getBlock());
        if (f == null) return false;
        // Las enredaderas lloronas cuelgan del techo: su base es la de arriba
        BlockPos junto = f == Blocks.WEEPING_VINES ? pos.above() : pos.below();
        return familiaBase(level.getBlockState(junto).getBlock()) != f;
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

    // ---------- Árboles, hongos gigantes y coro ----------

    /** El brote que se planta al cortar este tronco (null si no es un tronco natural). */
    public static Block broteDe(Block b) {
        if (b == Blocks.OAK_LOG) return Blocks.OAK_SAPLING;
        if (b == Blocks.SPRUCE_LOG) return Blocks.SPRUCE_SAPLING;
        if (b == Blocks.BIRCH_LOG) return Blocks.BIRCH_SAPLING;
        if (b == Blocks.JUNGLE_LOG) return Blocks.JUNGLE_SAPLING;
        if (b == Blocks.ACACIA_LOG) return Blocks.ACACIA_SAPLING;
        if (b == Blocks.DARK_OAK_LOG) return Blocks.DARK_OAK_SAPLING;
        if (b == Blocks.MANGROVE_LOG) return Blocks.MANGROVE_PROPAGULE;
        if (b == Blocks.CHERRY_LOG) return Blocks.CHERRY_SAPLING;
        if (b == Blocks.PALE_OAK_LOG) return Blocks.PALE_OAK_SAPLING;
        if (b == Blocks.CRIMSON_STEM) return Blocks.CRIMSON_FUNGUS;
        if (b == Blocks.WARPED_STEM) return Blocks.WARPED_FUNGUS;
        if (b == Blocks.CHORUS_PLANT) return Blocks.CHORUS_FLOWER;
        return null;
    }

    /** Tallo de hongo gigante: el color sale del sombrero que tenga pegado. */
    public static Block hongoJunto(ServerLevel level, BlockPos pos) {
        for (BlockPos p : new BlockPos[]{pos.above(), pos.north(), pos.south(), pos.east(), pos.west()}) {
            BlockState st = level.getBlockState(p);
            if (st.is(Blocks.RED_MUSHROOM_BLOCK)) return Blocks.RED_MUSHROOM;
            if (st.is(Blocks.BROWN_MUSHROOM_BLOCK)) return Blocks.BROWN_MUSHROOM;
        }
        return null;
    }

    private static boolean sePuedePlantar(ServerLevel level, BlockPos pos, Block brote) {
        return level.getBlockState(pos).canBeReplaced() && brote.defaultBlockState().canSurvive(level, pos);
    }

    private static int contar(ServerPlayer player, Item item) {
        if (player.isCreative()) return Integer.MAX_VALUE;
        Inventory inv = player.getInventory();
        int n = 0;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack st = inv.getItem(i);
            if (!st.isEmpty() && st.is(item)) n += st.getCount();
        }
        return n;
    }

    private static boolean plantar(ServerLevel level, BlockPos pos, Block brote, ServerPlayer player) {
        if (!sePuedePlantar(level, pos, brote) || !quitarDelInventario(player, brote.asItem())) return false;
        level.setBlock(pos, brote.defaultBlockState(), Block.UPDATE_ALL);
        return true;
    }

    /**
     * Replanta con brotes del inventario donde estaban los troncos de abajo.
     * Roble oscuro y pálido: solo con 4 (en cuadro). Abeto y jungla en cuadro: 4 si hay 4, si no 1.
     */
    public static void replantarArboles(ServerLevel level, ServerPlayer player, Map<BlockPos, Block> candidatos) {
        Map<Block, Set<BlockPos>> porTipo = new HashMap<>();
        candidatos.forEach((pos, brote) -> {
            if (sePuedePlantar(level, pos, brote)) porTipo.computeIfAbsent(brote, k -> new HashSet<>()).add(pos);
        });
        porTipo.forEach((brote, lugares) -> {
            boolean soloCuatro = brote == Blocks.DARK_OAK_SAPLING || brote == Blocks.PALE_OAK_SAPLING;
            boolean puedeCuatro = soloCuatro || brote == Blocks.SPRUCE_SAPLING || brote == Blocks.JUNGLE_SAPLING;
            Set<BlockPos> usados = new HashSet<>();
            if (puedeCuatro) {
                for (BlockPos p : new ArrayList<>(lugares)) {
                    if (usados.contains(p)) continue;
                    BlockPos[] cuadro = {p, p.east(), p.south(), p.east().south()};
                    boolean completo = true;
                    for (BlockPos q : cuadro) completo &= lugares.contains(q) && !usados.contains(q);
                    if (!completo) continue;
                    for (BlockPos q : cuadro) usados.add(q);
                    if (contar(player, brote.asItem()) >= 4) {
                        for (BlockPos q : cuadro) plantar(level, q, brote, player);
                    } else if (!soloCuatro) {
                        plantar(level, p, brote, player);
                    }
                }
            }
            if (soloCuatro) return;
            for (BlockPos p : lugares) {
                if (!usados.contains(p)) plantar(level, p, brote, player);
            }
        });
    }
}
