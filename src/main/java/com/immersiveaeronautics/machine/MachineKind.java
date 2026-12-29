package com.immersiveaeronautics.machine;

public enum MachineKind {
    TANK("insulated_tank"), COMPRESSOR("industrial_compressor"), HEAT_EXCHANGER("industrial_heat_exchanger"), REACTOR("chemical_reactor"),
    SETTLER("mixer_settler"),
    SPACECRAFT("spacecraft"), SPINNER("spinning_machine"), LOOM("industrial_loom"), BREEDER("breeding_vat");
    private final String id;
    MachineKind(String id) { this.id = id; }
    public boolean industrial() { return this==BREEDER || this==SETTLER || this==COMPRESSOR || this==HEAT_EXCHANGER || this==REACTOR || textile(); }
    public boolean textile() { return this==SPINNER || this==LOOM; }
    public boolean hasItemSlots() { return this==BREEDER || this==REACTOR || textile(); }
    public String id() { return id; }
}
