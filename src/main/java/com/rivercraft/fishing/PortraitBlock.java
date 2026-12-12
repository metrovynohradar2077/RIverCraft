package com.rivercraft.fishing;

import net.minecraft.core.BlockPos;
import static com.rivercraft.fishing.PortraitLayout.*;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** One collectible, up to sixteen wall tiles. The lower-left tile anchors each group. */
public final class PortraitBlock extends HorizontalDirectionalBlock {
    public static final IntegerProperty PART=IntegerProperty.create("part",0,PortraitLayout.MAX_PART);
    public PortraitBlock() {
        super(BlockBehaviour.Properties.of().strength(.4F).sound(SoundType.WOOD).pushReaction(net.minecraft.world.level.material.PushReaction.BLOCK).noOcclusion().noCollission());
        registerDefaultState(stateDefinition.any().setValue(FACING,Direction.NORTH).setValue(PART,0));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) { builder.add(FACING,PART); }
    @Override public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        Direction face=ctx.getClickedFace(); if(!face.getAxis().isHorizontal()) return null;
        BlockState state=defaultBlockState().setValue(FACING,face);
        return state.canSurvive(ctx.getLevel(),ctx.getClickedPos())?state:null;
    }
    private static BlockPos tile(BlockPos anchor,Direction front,int part) { return anchor.relative(front.getCounterClockWise(),dx(part)).above(dy(part)); }
    private static BlockPos anchor(BlockPos pos,Direction front,int part) { return pos.relative(front.getClockWise(),dx(part)).below(dy(part)); }
    private boolean matches(Level level,BlockPos pos,Direction front,int part) {
        BlockState state=level.getBlockState(pos);
        return state.is(this)&&state.getValue(FACING)==front&&state.getValue(PART)==part;
    }
    @Override public InteractionResult use(BlockState state,Level level,BlockPos pos,Player player,InteractionHand hand,BlockHitResult hit) {
        if(hand!=InteractionHand.MAIN_HAND||!player.isShiftKeyDown()||!player.getItemInHand(hand).isEmpty()) return InteractionResult.PASS;
        if(level.isClientSide) return InteractionResult.SUCCESS;
        Direction front=state.getValue(FACING); int old=state.getValue(PART), next=PortraitLayout.next(old);
        BlockPos base=anchor(pos,front,old);
        for(int i=first(old);i<=last(old);i++) {
            BlockPos at=tile(base,front,i);
            if(!level.hasChunkAt(at)||!matches(level,at,front,i)||(!level.mayInteract(player,at)||!player.mayUseItemAt(at,front,player.getItemInHand(hand)))) return InteractionResult.FAIL;
        }
        for(int i=first(next);i<=last(next);i++) {
            BlockPos at=tile(base,front,i);
            if((at.getX()>>4)!=(base.getX()>>4)||(at.getZ()>>4)!=(base.getZ()>>4)||level.isOutsideBuildHeight(at)||!level.hasChunkAt(at)||!level.getWorldBorder().isWithinBounds(at)||(!level.mayInteract(player,at)||!player.mayUseItemAt(at,front,player.getItemInHand(hand)))) return InteractionResult.FAIL;
            boolean existing=false;
            for(int k=first(old);k<=last(old);k++) if(at.equals(tile(base,front,k))) existing=true;
            if((!existing&&!level.getBlockState(at).isAir())||!state.canSurvive(level,at)) {
                player.displayClientMessage(Component.translatable("rivercraft.portrait.space"),false); return InteractionResult.FAIL;
            }
        }
        // Replace retained tiles first, so removal of obsolete tiles cannot remove the new group.
        for(int i=first(next);i<=last(next);i++) level.setBlock(tile(base,front,i),state.setValue(PART,i),Block.UPDATE_ALL);
        for(int i=first(old);i<=last(old);i++) {
            BlockPos at=tile(base,front,i);
            if(matches(level,at,front,i)) level.removeBlock(at,false);
        }
        return InteractionResult.CONSUME;
    }
    @Override public boolean canSurvive(BlockState state,LevelReader level,BlockPos pos) {
        Direction front=state.getValue(FACING); BlockPos support=pos.relative(front.getOpposite());
        return level.getBlockState(support).isFaceSturdy(level,support,front);
    }
    @Override public BlockState updateShape(BlockState state,Direction direction,BlockState neighbor,LevelAccessor level,BlockPos pos,BlockPos neighborPos) {
        if(direction==state.getValue(FACING).getOpposite()&&!state.canSurvive(level,pos)) return Blocks.AIR.defaultBlockState();
        return super.updateShape(state,direction,neighbor,level,pos,neighborPos);
    }
    @Override public void onRemove(BlockState state,Level level,BlockPos pos,BlockState replacement,boolean moving) {
        if(!level.isClientSide&&!replacement.is(this)) {
            int part=state.getValue(PART); Direction front=state.getValue(FACING); BlockPos base=anchor(pos,front,part);
            // Only the originally broken tile drops loot. Siblings are removed without drops.
            for(int i=first(part);i<=last(part);i++) {
                BlockPos at=tile(base,front,i);
                if(!at.equals(pos)&&level.hasChunkAt(at)&&matches(level,at,front,i)) level.removeBlock(at,false);
            }
        }
        super.onRemove(state,level,pos,replacement,moving);
    }
    @Override public VoxelShape getShape(BlockState state,BlockGetter level,BlockPos pos,CollisionContext ctx) {
        return switch(state.getValue(FACING)) {
            case NORTH -> Block.box(0,0,12,16,16,16); case SOUTH -> Block.box(0,0,0,16,16,4);
            case EAST -> Block.box(0,0,0,4,16,16); case WEST -> Block.box(12,0,0,16,16,16);
            default -> Block.box(0,0,12,16,16,16);
        };
    }
    @Override public BlockState rotate(BlockState state,Rotation rotation) { return state.setValue(FACING,rotation.rotate(state.getValue(FACING))); }
    @Override public BlockState mirror(BlockState state,Mirror mirror) { return state.rotate(mirror.getRotation(state.getValue(FACING))); }
}
