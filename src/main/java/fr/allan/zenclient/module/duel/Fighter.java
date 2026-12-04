package fr.allan.zenclient.module.duel;

public final class Fighter {
    public double x;
    public double y;
    public double z;
    public double vx;
    public double vz;
    public float health = 20.0F;
    public float absorption;
    public float maxHealth = 20.0F;
    public double armor;
    public double toughness;
    public float protection;
    public int resistance = -1;
    public int invulnerableTime;
    public float lastHurt;
    public boolean onGround = true;
    public double width = 0.6;
    public double height = 1.8;
    public double eye = 1.62;
    public boolean player;
    public boolean totemReady;
    public int spareTotems;
    public int pops;

    public float ehp() {
        return this.health + this.absorption;
    }

    public Fighter copy() {
        Fighter f = new Fighter();
        f.x = this.x;
        f.y = this.y;
        f.z = this.z;
        f.vx = this.vx;
        f.vz = this.vz;
        f.health = this.health;
        f.absorption = this.absorption;
        f.maxHealth = this.maxHealth;
        f.armor = this.armor;
        f.toughness = this.toughness;
        f.protection = this.protection;
        f.resistance = this.resistance;
        f.invulnerableTime = this.invulnerableTime;
        f.lastHurt = this.lastHurt;
        f.onGround = this.onGround;
        f.width = this.width;
        f.height = this.height;
        f.eye = this.eye;
        f.player = this.player;
        f.totemReady = this.totemReady;
        f.spareTotems = this.spareTotems;
        f.pops = this.pops;
        return f;
    }
}
