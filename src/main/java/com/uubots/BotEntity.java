package com.uubots;

import com.uubots.core.*;
import com.uubots.core.ChatBrain.Event;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public class BotEntity extends PathfinderMob {
    public enum Style {
        SWORD(Items.DIAMOND_SWORD, false, true), AXE(Items.DIAMOND_AXE, false, true),
        SHIELD(Items.DIAMOND_SWORD, true, true), UHC(Items.DIAMOND_AXE, true, true),
        SMP(Items.IRON_SWORD, true, false), MACE(Items.MACE, false, true),
        POT(Items.DIAMOND_SWORD, false, true), CRYSTAL(Items.DIAMOND_SWORD, true, true);

        final Item weapon;
        final boolean shield, diamond;
        Style(Item weapon, boolean shield, boolean diamond) {
            this.weapon = weapon; this.shield = shield; this.diamond = diamond;
        }
    }

    public Difficulty difficulty = Difficulty.NORMAL;
    public String team = "";
    private Style style = Style.SWORD;
    private int cooldown, seenFor, strafeDir = 1, apples = 2, eating, blocking, hitsTaken, farFor;
    private long lastHit;
    private int special;
    private boolean smashing;

    public BotEntity(EntityType<? extends BotEntity> type, Level level) {
        super(type, level);
        setPersistenceRequired();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 20)
                .add(Attributes.MOVEMENT_SPEED, 0.3)
                .add(Attributes.ATTACK_DAMAGE, 1)
                .add(Attributes.FOLLOW_RANGE, 48);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.8) {
            @Override public boolean canUse() { return getTarget() == null && super.canUse(); }
            @Override public boolean canContinueToUse() { return getTarget() == null && super.canContinueToUse(); }
        });
        goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 8));
    }

    public String botName() { return hasCustomName() ? getCustomName().getString() : "Bot"; }

    public Personality personality() {
        return Personality.parse(BotManager.MEMORY.get("personality|" + botName(), ""), Personality.FRIENDLY);
    }

    public boolean allied(BotEntity other) {
        return (!team.isEmpty() && team.equalsIgnoreCase(other.team))
                || BotManager.MEMORY.relation(botName(), other.botName()) >= Memory.FRIEND;
    }

    public void equip(Style newStyle) {
        style = newStyle;
        boolean d = style.diamond;
        setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(style.weapon));
        setItemSlot(EquipmentSlot.OFFHAND, style.shield ? new ItemStack(Items.SHIELD) : ItemStack.EMPTY);
        setItemSlot(EquipmentSlot.HEAD, new ItemStack(d ? Items.DIAMOND_HELMET : Items.IRON_HELMET));
        setItemSlot(EquipmentSlot.CHEST, new ItemStack(d ? Items.DIAMOND_CHESTPLATE : Items.IRON_CHESTPLATE));
        setItemSlot(EquipmentSlot.LEGS, new ItemStack(d ? Items.DIAMOND_LEGGINGS : Items.IRON_LEGGINGS));
        setItemSlot(EquipmentSlot.FEET, new ItemStack(d ? Items.DIAMOND_BOOTS : Items.IRON_BOOTS));
        applyArmor();
        for (EquipmentSlot slot : EquipmentSlot.values()) setDropChance(slot, 0f);
        int health = BotManager.MEMORY.number("health|" + botName());
        if (health > 0 && health != (int) getMaxHealth()) {
            getAttribute(Attributes.MAX_HEALTH).setBaseValue(health);
            setHealth(health);
        }
    }

    private void applyArmor() {
        Item[] set = switch (BotManager.MEMORY.get("armor|" + botName(), "")) {
            case "leather" -> new Item[]{Items.LEATHER_HELMET, Items.LEATHER_CHESTPLATE, Items.LEATHER_LEGGINGS, Items.LEATHER_BOOTS};
            case "iron" -> new Item[]{Items.IRON_HELMET, Items.IRON_CHESTPLATE, Items.IRON_LEGGINGS, Items.IRON_BOOTS};
            case "diamond" -> new Item[]{Items.DIAMOND_HELMET, Items.DIAMOND_CHESTPLATE, Items.DIAMOND_LEGGINGS, Items.DIAMOND_BOOTS};
            case "netherite" -> new Item[]{Items.NETHERITE_HELMET, Items.NETHERITE_CHESTPLATE, Items.NETHERITE_LEGGINGS, Items.NETHERITE_BOOTS};
            case "none" -> new Item[]{Items.AIR, Items.AIR, Items.AIR, Items.AIR};
            default -> null;
        };
        if (set == null) return;
        EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
        for (int i = 0; i < 4; i++) setItemSlot(slots[i], new ItemStack(set[i]));
    }

    void refresh() { equip(style); }

    void addApple() { apples = Math.min(apples + 1, 5); }

    /** With learning on, mostly picks the style that has won the most, sometimes experiments. */
    private Style learnedStyle(Style current) {
        Memory m = BotManager.MEMORY;
        if (!m.get("learn|" + botName(), "off").equals("on")) return current;
        Style[] all = Style.values();
        if (BotManager.RANDOM.nextInt(4) == 0) return all[BotManager.RANDOM.nextInt(all.length)];
        Style best = current;
        for (Style s : all)
            if (m.number("score|" + botName() + "|" + s) > m.number("score|" + botName() + "|" + best)) best = s;
        return best;
    }

    private void score(int delta) {
        Memory m = BotManager.MEMORY;
        String key = "score|" + botName() + "|" + style;
        if (m.flag("memory")) m.set(key, Integer.toString(m.number(key) + delta));
    }

    /** Style-specific moves. Returns true if this tick was used up. */
    private boolean specialMove(LivingEntity target, double distance) {
        if (smashing) {
            resetFallDistance();
            if (getDeltaMovement().y < 0 && distance < 3.5) {
                swing(InteractionHand.MAIN_HAND);
                if (BotManager.RANDOM.nextDouble() < difficulty.accuracy) target.hurt(damageSources().mobAttack(this), 14);
                smashing = false;
            } else if (onGround() && special < 90) smashing = false;
        }
        if (special > 0) { special--; return false; }
        Vec3 to = target.position().subtract(position());
        if (style == Style.MACE && onGround() && distance > 2 && distance < 7) {
            Vec3 dir = to.normalize();
            setDeltaMovement(dir.x * 0.5, 0.9, dir.z * 0.5);
            hurtMarked = true;
            smashing = true;
            special = 100;
            return true;
        }
        if (style == Style.POT && getHealth() < getMaxHealth() * 0.6) {
            level().levelEvent(2007, blockPosition(), 0xF82423);
            heal(8);
            special = 120;
            return true;
        }
        if (style == Style.UHC && distance > 7 && hasLineOfSight(target)) {
            Arrow arrow = new Arrow(level(), this, new ItemStack(Items.ARROW), new ItemStack(Items.BOW));
            double flat = Math.sqrt(to.x * to.x + to.z * to.z);
            arrow.shoot(to.x, target.getY(0.33) - arrow.getY() + flat * 0.2, to.z, 1.6f,
                    (float) (12 * (1.05 - difficulty.accuracy)));
            level().addFreshEntity(arrow);
            special = 30 + difficulty.cooldown;
            return true;
        }
        if (style == Style.CRYSTAL && distance > 3 && distance < 7 && hasLineOfSight(target)) {
            // Simplified crystal PvP: no obsidian needed and no block damage.
            EndCrystal crystal = new EndCrystal(level(), target.getX() + 1, target.getY(), target.getZ());
            crystal.setShowBottom(false);
            crystal.setInvulnerable(true);
            level().addFreshEntity(crystal);
            BotManager.later(20 + difficulty.reaction, () -> {
                if (crystal.isRemoved()) return;
                crystal.discard();
                if (isAlive()) level().explode(this, crystal.getX(), crystal.getY(), crystal.getZ(), 3f, Level.ExplosionInteraction.NONE);
            });
            special = 60 + difficulty.cooldown;
            return true;
        }
        return false;
    }

    @Override
    public boolean causeFallDamage(float distance, float multiplier, DamageSource source) {
        return style != Style.MACE && super.causeFallDamage(distance, multiplier, source);
    }

    public void calm() {
        setTarget(null);
        getNavigation().stop();
        stopUsingItem();
        if (eating > 0) equip(style);
        eating = blocking = seenFor = farFor = 0;
        smashing = false;
    }

    @Override
    public void aiStep() {
        updateSwingTime();
        super.aiStep();
        if (!level().isClientSide && getTarget() == null && tickCount % 10 == 0) {
            level().getEntitiesOfClass(BotEntity.class, getBoundingBox().inflate(16), b -> b != this && b.getTarget() != null)
                    .stream().findFirst().ifPresent(b -> getLookControl().setLookAt(b, 30, 30));
        }
        // Out of combat: heal slowly and restock apples.
        if (!level().isClientSide && getTarget() == null && tickCount % 20 == 0) {
            heal(1);
            if (getHealth() >= getMaxHealth()) apples = 2;
        }
    }

    /** Records a bot beating a player; bot deaths are handled in die(). */
    @Override
    public boolean killedEntity(ServerLevel world, LivingEntity victim) {
        if (victim instanceof Player) {
            String other = victim.getName().getString();
            if (BotManager.MEMORY.flag("memory")) BotManager.MEMORY.recordFight(botName(), other);
            score(1);
            if (victim instanceof ServerPlayer sp && personality() == Personality.FRIENDLY)
                Extras.whisper(sp, botName(), "gg, no hard feelings");
            BotManager.say(this, getHealth() < 6 ? Event.CLOSE : Event.WIN, other);
            calm();
        }
        return super.killedEntity(world, victim);
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (cooldown > 0) cooldown--;
        LivingEntity target = getTarget();
        if (target == null) return;
        if (!target.isAlive() || target.level() != level() || distanceTo(target) > 48
                || (target instanceof Player p && (p.isCreative() || p.isSpectator()))) {
            calm();
            return;
        }
        getLookControl().setLookAt(target, 60, 60);
        if (++seenFor < difficulty.reaction) return;

        double distance = distanceTo(target);
        Personality personality = personality();

        if (eating > 0) {
            if (--eating == 0) {
                addEffect(new MobEffectInstance(MobEffects.REGENERATION, 100, 1));
                addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 2400, 0));
                equip(style);
            } else retreat(target);
            return;
        }
        if (getHealth() < getMaxHealth() * personality.retreatAt && apples > 0) {
            apples--;
            eating = 32;
            stopUsingItem();
            blocking = 0;
            setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.GOLDEN_APPLE));
            startUsingItem(InteractionHand.MAIN_HAND);
            BotManager.say(this, Event.LOW, target.getName().getString());
            return;
        }
        if (blocking > 0) {
            if (--blocking == 0) stopUsingItem();
            return;
        }

        if (specialMove(target, distance)) return;

        farFor = distance > 12 ? farFor + 1 : 0;
        if (farFor == 60) BotManager.say(this, Event.RUNNER, target.getName().getString());

        if (distance > 3.2) {
            getNavigation().moveTo(target, difficulty.speed);
        } else {
            getNavigation().stop();
            if (BotManager.RANDOM.nextInt(15) == 0) strafeDir = -strafeDir;
            float side = BotManager.RANDOM.nextDouble() < difficulty.strafe ? strafeDir * 0.8f : 0;
            getMoveControl().strafe(distance < 2 ? -0.6f : 0.3f, side);
        }
        if (horizontalCollision && onGround()) getJumpControl().jump();

        if (cooldown == 0 && distance <= 3.2 && hasLineOfSight(target)) {
            cooldown = difficulty.cooldown;
            swing(InteractionHand.MAIN_HAND);
            if (BotManager.RANDOM.nextDouble() < difficulty.accuracy) doHurtTarget(target);
            if (BotManager.RANDOM.nextDouble() < difficulty.jumpCrit && onGround()) getJumpControl().jump();
            else if (style.shield && BotManager.RANDOM.nextDouble() < difficulty.block * 0.5) {
                startUsingItem(InteractionHand.OFF_HAND);
                blocking = 14;
            }
        }
    }

    private void retreat(LivingEntity threat) {
        if (!getNavigation().isDone()) return;
        Vec3 away = position().subtract(threat.position()).normalize().scale(8);
        getNavigation().moveTo(getX() + away.x, getY(), getZ() + away.z, difficulty.speed);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean hurt = super.hurt(source, amount);
        if (hurt && isAlive() && source.getEntity() instanceof LivingEntity attacker && attacker != this) {
            if (getTarget() == null) setTarget(attacker);
            long now = level().getGameTime();
            hitsTaken = now - lastHit < 25 ? hitsTaken + 1 : 1;
            lastHit = now;
            if (hitsTaken == 3) BotManager.say(this, Event.COMBOED, attacker.getName().getString());
        }
        return hurt;
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (!(level() instanceof ServerLevel world)) return;
        Memory memory = BotManager.MEMORY;
        String name = botName();
        if (source.getEntity() instanceof LivingEntity killer && (killer instanceof Player || killer instanceof BotEntity)) {
            String k = killer instanceof BotEntity b ? b.botName() : killer.getName().getString();
            if (memory.flag("memory")) memory.recordFight(k, name);
            if (memory.flag("economy")) memory.pay(name, k, Math.min(10, memory.balance(name)));
            BotManager.say(this, memory.timesBeat(k, name) >= 3 ? Event.TILT : Event.LOSE, k);
            if (killer instanceof BotEntity b) {
                BotManager.say(b, b.getHealth() < 6 ? Event.CLOSE : Event.WIN, name);
                b.calm();
            }
        }
        score(-1);
        if (source.getEntity() instanceof BotEntity b) b.score(1);
        Extras.onBotDeath(name);
        scheduleRespawn(world);
    }

    private BlockPosHolder home;
    private record BlockPosHolder(double x, double y, double z) {}

    public void setHome(double x, double y, double z) { home = new BlockPosHolder(x, y, z); }

    private void scheduleRespawn(ServerLevel world) {
        BlockPosHolder at = home != null ? home : new BlockPosHolder(getX(), getY(), getZ());
        Component name = getCustomName();
        Difficulty d = difficulty;
        Style s = style;
        String t = team;
        BotManager.respawnLater(() -> {
            BotEntity bot = UUBots.BOT.create(world);
            if (bot == null) return;
            bot.moveTo(at.x(), at.y(), at.z(), 0, 0);
            bot.setHome(at.x(), at.y(), at.z());
            bot.setCustomName(name);
            bot.setCustomNameVisible(true);
            bot.difficulty = d;
            bot.team = t;
            bot.equip(bot.learnedStyle(s));
            world.addFreshEntity(bot);
        });
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putString("Difficulty", difficulty.name());
        tag.putString("Style", style.name());
        tag.putString("Team", team);
        if (home != null) {
            tag.putDouble("HomeX", home.x());
            tag.putDouble("HomeY", home.y());
            tag.putDouble("HomeZ", home.z());
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        difficulty = Difficulty.parse(tag.getString("Difficulty"), Difficulty.NORMAL);
        team = tag.getString("Team");
        for (Style s : Style.values()) if (s.name().equals(tag.getString("Style"))) style = s;
        if (tag.contains("HomeX")) setHome(tag.getDouble("HomeX"), tag.getDouble("HomeY"), tag.getDouble("HomeZ"));
    }

    @Override
    public boolean removeWhenFarAway(double distance) { return false; }
}
