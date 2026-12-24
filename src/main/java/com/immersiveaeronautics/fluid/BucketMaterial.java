package com.immersiveaeronautics.fluid;

public enum BucketMaterial {
    METAL("metal"),
    PLASTIC("plastic"),
    COATED_METAL("coated_metal");

    private final String key;

    BucketMaterial(String key) { this.key = key; }

    public String translationKey() { return "bucket_material.immersive_aeronautics." + key; }
}
