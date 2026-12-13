package net.squareshaper.neostamina.registry;

import net.fabricmc.fabric.api.particle.v1.FabricParticleTypes;
import net.minecraft.particle.ParticleType;
import net.minecraft.particle.SimpleParticleType;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.entry.RegistryEntry;
import net.squareshaper.neostamina.Neostamina;

public class ParticleRegistry {
    public static final SimpleParticleType ENERGIZED_PARTICLE = register("energized_particle", FabricParticleTypes.simple());

    public static void init() {

    }

    private static SimpleParticleType register(String name, SimpleParticleType effect) {
        Registry.registerReference(Registries.PARTICLE_TYPE, Neostamina.id(name), effect);
        return effect;
    }
}
