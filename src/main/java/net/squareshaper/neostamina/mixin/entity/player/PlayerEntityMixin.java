package net.squareshaper.neostamina.mixin.entity.player;

import com.google.common.collect.HashMultimap;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.fluid.Fluid;
import net.minecraft.registry.Registries;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.GameMode;
import net.minecraft.world.World;
import net.squareshaper.neostamina.Neostamina;
import net.squareshaper.neostamina.entity.StaminaUsingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Optional;

@Mixin(PlayerEntity.class)
public abstract class PlayerEntityMixin extends LivingEntity implements StaminaUsingEntity {
    @Shadow
    public abstract boolean isInCreativeMode();

    @Shadow
    public abstract boolean isCreative();

    protected PlayerEntityMixin(EntityType<? extends LivingEntity> entityType, World world) {
        super(entityType, world);
    }

    @Inject(method = "tick", at = @At("TAIL"))
    public void neostamina$tick(CallbackInfo ci) {
        if (!this.getWorld().isClient()) {

            this.getAttributes().addTemporaryModifiers(getNaturalStaminaModifiers());

            // Exhaustion code
            /** TODO: Change how exhaustion applies
             * Based on how many hearts you have when you deplete your stamina
             *
             * For instance if you're above 5 hearts you deplete your stamina you'd get exaustion 1 for 1 minute. This is the current exaustion effect with slowness 1, fatigue 1, and weakness 1.
             *
             * If you're above 1 heart but less than 5 when depleting stamina you'd get exaustion 2 for 1:30, which would be like slowness 2, fatigue 2, and weakness 2.
             *
             * If you're at or less than 1 heart when depleting stamina you'd get exaustion 3 for 2 minutes, which would be slowness 3 fatigue 3 and weakness 3.
             *
             * The only way to cancel the exaustion effect before the timer runs out is by sleeping (which refills stamina), or recovering more than half of your stamina (1000 stps).
             */
            if (Neostamina.SERVER_CONFIG.players_can_exhaust) {
                Optional<RegistryEntry.Reference<StatusEffect>> exhausted_status_effect = Registries.STATUS_EFFECT.getEntry(Neostamina.SERVER_CONFIG.exhausted_status_effect_identifier.get());
                if (exhausted_status_effect.isPresent()) {
                    if (this.neostamina$getStamina() <= 0) {
                        if (!this.hasStatusEffect(exhausted_status_effect.get())) {
                            this.addStatusEffect(new StatusEffectInstance(exhausted_status_effect.get(), -1, 0, false, false, true));
                        }
                    } else {
                        this.removeStatusEffect(exhausted_status_effect.get());
                    }
                }
            }
        }
    }

    @Inject(method = "createPlayerAttributes", at = @At("RETURN"))
    private static void neostamina$createPlayerAttributes(CallbackInfoReturnable<DefaultAttributeContainer.Builder> cir) {
        cir.getReturnValue()
                .add(Neostamina.MIN_MAX_STAMINA, 0.0)
                .add(Neostamina.MAX_STAMINA, 0.0)
                .add(Neostamina.STAMINA_REGENERATION_DOUBLING_INTERVAL, 0.0)
                .add(Neostamina.DEPLETED_STAMINA_REGENERATION_DELAY_THRESHOLD, 0.0)
                .add(Neostamina.STAMINA_REGENERATION_DELAY_THRESHOLD, 0.0)
                .add(Neostamina.STAMINA_TICK_THRESHOLD, 0.0)
        ;
    }

    @Inject(method = "jump", at = @At("HEAD"), cancellable = true)
    public void neostamina$pre_jump(CallbackInfo ci) {
        if (!this.isCreative() && !this.isSpectator() && Neostamina.SERVER_CONFIG.staminaConsumptionAndActionBlockingRules.jumping_is_blocked_by_stamina && this.neostamina$getStamina() <= 0) {
            ci.cancel();
        }
    }

    @Inject(method = "jump", at = @At("RETURN"))
    public void neostamina$post_jump(CallbackInfo ci) {
        if (!this.isCreative() && !this.isSpectator() && Neostamina.SERVER_CONFIG.staminaConsumptionAndActionBlockingRules.jumping_costs_stamina) {
            if (this.isSprinting()) {
                this.neostamina$addStamina(-this.neostamina$getSprintJumpingActionStaminaCost(), Neostamina.SERVER_CONFIG.shouldDisableStaminaRegeneration.jumping_disables_stamina_regen);
            } else {
                this.neostamina$addStamina(-this.neostamina$getJumpingActionStaminaCost(), Neostamina.SERVER_CONFIG.shouldDisableStaminaRegeneration.jumping_disables_stamina_regen);
            }
        }
    }

    @Override
    protected void swimUpward(TagKey<Fluid> fluid) {
        if ((this.isCreative() || this.isSpectator()) || !Neostamina.SERVER_CONFIG.staminaConsumptionAndActionBlockingRules.swimming_is_blocked_by_stamina || this.neostamina$getStamina() > 0) {
            super.swimUpward(fluid);
        }
    }

    @Unique
    private HashMultimap<RegistryEntry<EntityAttribute>, EntityAttributeModifier> getNaturalStaminaModifiers() {
        HashMultimap<RegistryEntry<EntityAttribute>, EntityAttributeModifier> hashMultimap = HashMultimap.create();
        hashMultimap.put(Neostamina.STAMINA_REGENERATION, new EntityAttributeModifier(Neostamina.id("natural_stamina_regeneration_modifier"), Neostamina.SERVER_CONFIG.naturalPlayerAttributeValues.natural_stamina_regeneration, EntityAttributeModifier.Operation.ADD_VALUE));
        hashMultimap.put(Neostamina.STAMINA_REGENERATION_EFFECT, new EntityAttributeModifier(Neostamina.id("stamina_regeneration_effect_modifier"), Neostamina.SERVER_CONFIG.stamina_regeneration_effect, EntityAttributeModifier.Operation.ADD_VALUE));
        hashMultimap.put(Neostamina.MIN_MAX_STAMINA, new EntityAttributeModifier(Neostamina.id("natural_min_max_stamina_modifier"), Neostamina.SERVER_CONFIG.naturalPlayerAttributeValues.natural_min_max_stamina, EntityAttributeModifier.Operation.ADD_VALUE));
        hashMultimap.put(Neostamina.MAX_STAMINA, new EntityAttributeModifier(Neostamina.id("natural_max_stamina_modifier"), Neostamina.SERVER_CONFIG.naturalPlayerAttributeValues.natural_max_stamina, EntityAttributeModifier.Operation.ADD_VALUE));
        hashMultimap.put(Neostamina.STAMINA_REGENERATION_DOUBLING_INTERVAL, new EntityAttributeModifier(Neostamina.id("natural_stamina_regeration_doubling_interval_modifier"), Neostamina.SERVER_CONFIG.naturalPlayerAttributeValues.natural_stamina_regeneration_doubling_interval, EntityAttributeModifier.Operation.ADD_VALUE));
        hashMultimap.put(Neostamina.DEPLETED_STAMINA_REGENERATION_DELAY_THRESHOLD, new EntityAttributeModifier(Neostamina.id("natural_depleted_stamina_regeneration_delay_threshold_modifier"), Neostamina.SERVER_CONFIG.naturalPlayerAttributeValues.natural_depleted_stamina_regeneration_delay_threshold, EntityAttributeModifier.Operation.ADD_VALUE));
        hashMultimap.put(Neostamina.STAMINA_REGENERATION_DELAY_THRESHOLD, new EntityAttributeModifier(Neostamina.id("natural_stamina_regeneration_delay_threshold_modifier"), Neostamina.SERVER_CONFIG.naturalPlayerAttributeValues.natural_stamina_regeneration_delay_threshold, EntityAttributeModifier.Operation.ADD_VALUE));
        hashMultimap.put(Neostamina.STAMINA_TICK_THRESHOLD, new EntityAttributeModifier(Neostamina.id("natural_stamina_tick_threshold_modifier"), Neostamina.SERVER_CONFIG.naturalPlayerAttributeValues.natural_stamina_tick_threshold, EntityAttributeModifier.Operation.ADD_VALUE));
        hashMultimap.put(Neostamina.RESERVED_STAMINA, new EntityAttributeModifier(Neostamina.id("natural_reserved_stamina_modifier"), Neostamina.SERVER_CONFIG.naturalPlayerAttributeValues.natural_reserved_stamina, EntityAttributeModifier.Operation.ADD_VALUE));
        hashMultimap.put(Neostamina.ITEM_SINGLE_USE_STAMINA_COST, new EntityAttributeModifier(Neostamina.id("natural_item_single_use_stamina_cost_modifier"), Neostamina.SERVER_CONFIG.naturalPlayerAttributeValues.natural_item_single_use_stamina_cost, EntityAttributeModifier.Operation.ADD_VALUE));
        hashMultimap.put(Neostamina.ITEM_CONTINUOUS_USE_STAMINA_COST, new EntityAttributeModifier(Neostamina.id("natural_item_continuous_use_stamina_cost_modifier"), Neostamina.SERVER_CONFIG.naturalPlayerAttributeValues.natural_item_continuous_use_stamina_cost, EntityAttributeModifier.Operation.ADD_VALUE));
        hashMultimap.put(Neostamina.SPRINTING_TICK_STAMINA_COST, new EntityAttributeModifier(Neostamina.id("natural_sprinting_tick_stamina_cost_modifier"), Neostamina.SERVER_CONFIG.naturalPlayerAttributeValues.natural_sprinting_tick_stamina_cost, EntityAttributeModifier.Operation.ADD_VALUE));
        hashMultimap.put(Neostamina.WALKING_TICK_STAMINA_COST, new EntityAttributeModifier(Neostamina.id("natural_walking_tick_stamina_cost_modifier"), Neostamina.SERVER_CONFIG.naturalPlayerAttributeValues.natural_walking_tick_stamina_cost, EntityAttributeModifier.Operation.ADD_VALUE));
        hashMultimap.put(Neostamina.CRAWLING_TICK_STAMINA_COST, new EntityAttributeModifier(Neostamina.id("natural_crawling_tick_stamina_cost_modifier"), Neostamina.SERVER_CONFIG.naturalPlayerAttributeValues.natural_crawling_tick_stamina_cost, EntityAttributeModifier.Operation.ADD_VALUE));
        hashMultimap.put(Neostamina.SWIMMING_TICK_STAMINA_COST, new EntityAttributeModifier(Neostamina.id("natural_swimming_tick_stamina_cost_modifier"), Neostamina.SERVER_CONFIG.naturalPlayerAttributeValues.natural_swimming_tick_stamina_cost, EntityAttributeModifier.Operation.ADD_VALUE));
        hashMultimap.put(Neostamina.WALKING_UNDERWATER_TICK_STAMINA_COST, new EntityAttributeModifier(Neostamina.id("natural_walking_underwater_tick_stamina_cost_modifier"), Neostamina.SERVER_CONFIG.naturalPlayerAttributeValues.natural_walking_underwater_tick_stamina_cost, EntityAttributeModifier.Operation.ADD_VALUE));
        hashMultimap.put(Neostamina.WALKING_IN_WATER_TICK_STAMINA_COST, new EntityAttributeModifier(Neostamina.id("natural_walking_in_water_tick_stamina_cost_modifier"), Neostamina.SERVER_CONFIG.naturalPlayerAttributeValues.natural_walking_in_water_tick_stamina_cost, EntityAttributeModifier.Operation.ADD_VALUE));
        hashMultimap.put(Neostamina.CLIMBING_TICK_STAMINA_COST, new EntityAttributeModifier(Neostamina.id("natural_climbing_tick_stamina_cost_modifier"), Neostamina.SERVER_CONFIG.naturalPlayerAttributeValues.natural_climbing_tick_stamina_cost, EntityAttributeModifier.Operation.ADD_VALUE));
        hashMultimap.put(Neostamina.MINING_TICK_STAMINA_COST, new EntityAttributeModifier(Neostamina.id("natural_mining_tick_stamina_cost_modifier"), Neostamina.SERVER_CONFIG.naturalPlayerAttributeValues.natural_mining_tick_stamina_cost, EntityAttributeModifier.Operation.ADD_VALUE));
        hashMultimap.put(Neostamina.ROWING_LAND_TICK_STAMINA_COST, new EntityAttributeModifier(Neostamina.id("natural_rowing_land_tick_stamina_cost_modifier"), Neostamina.SERVER_CONFIG.naturalPlayerAttributeValues.natural_rowing_land_tick_stamina_cost, EntityAttributeModifier.Operation.ADD_VALUE));
        hashMultimap.put(Neostamina.ROWING_WATER_TICK_STAMINA_COST, new EntityAttributeModifier(Neostamina.id("natural_rowing_water_tick_stamina_cost_modifier"), Neostamina.SERVER_CONFIG.naturalPlayerAttributeValues.natural_rowing_water_tick_stamina_cost, EntityAttributeModifier.Operation.ADD_VALUE));
        hashMultimap.put(Neostamina.ROWING_ICE_TICK_STAMINA_COST, new EntityAttributeModifier(Neostamina.id("natural_rowing_ice_tick_stamina_cost_modifier"), Neostamina.SERVER_CONFIG.naturalPlayerAttributeValues.natural_rowing_ice_tick_stamina_cost, EntityAttributeModifier.Operation.ADD_VALUE));
        hashMultimap.put(Neostamina.SPRINT_JUMPING_ACTION_STAMINA_COST, new EntityAttributeModifier(Neostamina.id("natural_action_stamina_cost_sprint_jumping_modifier"), Neostamina.SERVER_CONFIG.naturalPlayerAttributeValues.natural_action_stamina_cost_sprint_jumping, EntityAttributeModifier.Operation.ADD_VALUE));
        hashMultimap.put(Neostamina.JUMPING_ACTION_STAMINA_COST, new EntityAttributeModifier(Neostamina.id("natural_action_stamina_cost_jumping_modifier"), Neostamina.SERVER_CONFIG.naturalPlayerAttributeValues.natural_action_stamina_cost_jumping, EntityAttributeModifier.Operation.ADD_VALUE));
        hashMultimap.put(Neostamina.ATTACKING_ACTION_STAMINA_COST, new EntityAttributeModifier(Neostamina.id("natural_action_stamina_cost_attacking_modifier"), Neostamina.SERVER_CONFIG.naturalPlayerAttributeValues.natural_action_stamina_cost_attack, EntityAttributeModifier.Operation.ADD_VALUE));
        hashMultimap.put(Neostamina.INTERACTION_ACTION_STAMINA_COST, new EntityAttributeModifier(Neostamina.id("natural_action_stamina_cost_interaction_modifier"), Neostamina.SERVER_CONFIG.naturalPlayerAttributeValues.natural_action_stamina_cost_interaction, EntityAttributeModifier.Operation.ADD_VALUE));
        hashMultimap.put(Neostamina.SHIELD_BLOCK_ACTION_STAMINA_COST, new EntityAttributeModifier(Neostamina.id("natural_action_stamina_cost_shield_block_modifier"), Neostamina.SERVER_CONFIG.naturalPlayerAttributeValues.natural_action_stamina_cost_shield_block, EntityAttributeModifier.Operation.ADD_VALUE));
        return hashMultimap;
    }

    @WrapMethod(method = "isBlockBreakingRestricted")
    public boolean neostamina$wrapBlockBreakingRestricted(World world, BlockPos pos, GameMode gameMode, Operation<Boolean> original) {
        if (!this.isCreative() && !this.isSpectator() && Neostamina.SERVER_CONFIG.staminaConsumptionAndActionBlockingRules.breaking_blocks_is_blocked_by_stamina && this.neostamina$getStamina() <= 0) {
            return true;
        } else {
            return original.call(world, pos, gameMode);
        }
    }

    @WrapMethod(method = "interact")
    public ActionResult neostamina$wrapEntityInteract(Entity entity, Hand hand, Operation<ActionResult> original) {
        ActionResult result = original.call(entity, hand);

        if ((result == ActionResult.SUCCESS || result == ActionResult.SUCCESS_NO_ITEM_USED) && !this.isCreative() && !this.isSpectator()) {
            if (Neostamina.SERVER_CONFIG.staminaConsumptionAndActionBlockingRules.interacting_is_blocked_by_stamina && this.neostamina$getStamina() <= 0) {
                return ActionResult.FAIL;
            }
            if (Neostamina.SERVER_CONFIG.staminaConsumptionAndActionBlockingRules.interacting_costs_stamina && this.neostamina$getInteractionActionStaminaCost() > 0) {
                this.neostamina$addStamina(-this.neostamina$getInteractionActionStaminaCost(), Neostamina.SERVER_CONFIG.shouldDisableStaminaRegeneration.interacting_disables_stamina_regen);
            }
        }

        return result;
    }
}
