package org.hectoris919.assemblers;

public final class LeverMotion {
    public static final int IDLE_TICKS = 100;
    private static final double LOG_REFERENCE = Math.log1p(65535.0 / 1024.0);
    private static final double EPSILON = 1e-12;

    private final boolean assembled;
    private int blocks;
    private double duration;
    private double position;
    private double velocity;
    private double target;
    private int strokes;
    private int idleTicks;
    private boolean automatic;

    public LeverMotion(boolean assembled, int blocks) {
        this.assembled = assembled;
        this.position = home();
        this.target = home();
        setSize(blocks);
    }

    public static double travelTicks(int blocks) {
        return 12.0 + 2988.0 * Math.log1p((Math.max(1, blocks) - 1.0) / 1024.0) / LOG_REFERENCE;
    }

    public static int slots(int blocks) {
        int scale = Math.max(1, blocks / 64);
        return Math.min(16, 2 + 31 - Integer.numberOfLeadingZeros(scale));
    }

    public double home() { return assembled ? 1.0 : 0.0; }
    public boolean assembled() { return assembled; }
    public int blocks() { return blocks; }
    public double position() { return position; }
    public double velocity() { return velocity; }
    public double acceleration() { return 2.0 / (duration * duration); }
    public double target() { return target; }
    public int strokes() { return strokes; }
    public int idleTicks() { return idleTicks; }
    public boolean automatic() { return automatic; }

    public void setSize(int count) {
        blocks = Math.max(1, count);
        duration = travelTicks(blocks);
        if (automatic) updateSlotTarget();
    }

    public void resizeCarryingTravel(int count) {
        double fractionPaid = Math.min(1.0, duration / travelTicks(count));
        boolean wantedEnd = target == 1.0 - home();
        setSize(count);
        position = home() + (position - home()) * fractionPaid;
        velocity = 0;
        if (automatic && wantedEnd) {
            strokes = slots(blocks) - 1;
            updateSlotTarget();
        }
    }

    public void drag(double input) {
        if (!Double.isFinite(input)) return;
        automatic = false;
        strokes = 0;
        idleTicks = 0;
        target = Math.clamp(input, 0.0, 1.0);
    }

    public void release() { drag(home()); }

    public void stroke() {
        if (!automatic) {
            strokes = (int) Math.floor(Math.abs(position - home()) * (slots(blocks) - 1) + EPSILON);
        }
        automatic = true;
        strokes = Math.min(15, strokes + 1);
        idleTicks = 0;
        updateSlotTarget();
    }

    private void updateSlotTarget() {
        double fraction = Math.min(strokes, slots(blocks) - 1) / (double) (slots(blocks) - 1);
        target = assembled ? 1.0 - fraction : fraction;
    }

    public void maintainContact() { idleTicks = 0; }

    public void idleTick() {
        if (!automatic || ++idleTicks < IDLE_TICKS) return;
        idleTicks = 0;
        strokes = Math.max(0, Math.min(strokes, slots(blocks) - 1) - 1);
        updateSlotTarget();
        if (strokes == 0) automatic = false;
    }

    public void step() {
        double gap = target - position;
        if (Math.abs(gap) < EPSILON) {
            position = target;
            velocity = 0;
            return;
        }
        double acceleration = Math.copySign(acceleration(), gap);
        double nextVelocity = velocity + acceleration;
        double travel = (velocity + nextVelocity) * 0.5;
        if (Math.copySign(1.0, gap) * travel >= Math.abs(gap) - EPSILON) {
            position = target;
            velocity = 0;
        } else {
            double nextPosition = position + travel;
            position = Math.clamp(nextPosition, 0.0, 1.0);
            velocity = nextPosition > 0.0 && nextPosition < 1.0 ? nextVelocity : 0;
        }
    }

    public boolean atOppositeEnd() { return target == 1.0 - home() && position == target; }
    public boolean atRestAtHome() { return position == home() && target == home() && velocity == 0 && !automatic; }

    public void restore(double pos, double speed, boolean deployer, int requested, int elapsed) {
        if (!Double.isFinite(pos) || !Double.isFinite(speed)) return;
        position = Math.clamp(pos, 0.0, 1.0);
        velocity = Math.clamp(speed, -2.0 / duration, 2.0 / duration);
        automatic = deployer;
        strokes = Math.clamp(requested, 0, 15);
        idleTicks = Math.clamp(elapsed, 0, IDLE_TICKS - 1);
        if (automatic) updateSlotTarget(); else release();
    }
}
