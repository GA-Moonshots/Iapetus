package org.firstinspires.ftc.teamcode.subsystems;

import com.pedropathing.math.Pose;
import com.qualcomm.robotcore.hardware.CRServo;
import com.qualcomm.robotcore.hardware.DcMotorEx;
import com.seattlesolvers.solverslib.command.SubsystemBase;

import org.firstinspires.ftc.robotcore.external.navigation.AngleUnit;
import org.firstinspires.ftc.robotcore.external.navigation.DistanceUnit;
import org.firstinspires.ftc.teamcode.Iapetus;
import org.firstinspires.ftc.teamcode.utils.Constants;
import org.firstinspires.ftc.teamcode.utils.Tunables;

/**
 * ╔═══════════════════════════════════════════════════════════════════════════╗
 * ║                         LAUNCHER SUBSYSTEM                                ║
 * ║                                                                           ║
 * ║  Two flywheels launch; four continuous servos feed them.                  ║
 * ╚═══════════════════════════════════════════════════════════════════════════╝
 *
 * Speeds are wheel surface speed in m/s, so teleop's trigger and auto's
 * physics share one unit. Modes say who's in charge, for telemetry:
 *   MANUAL — LaunchManual, teleop's default command, following the trigger
 *   AUTO   — a pre-programmed command such as LaunchDynamic
 *   IDLE   — stopped
 *
 * Never reads a gamepad. Whatever command owns the launcher says what to do;
 * this only does it.
 *
 * The file, top to bottom:
 *   SETUP              hardware, state, constructor
 *   STANDARD METHODS   periodic(): the scheduler calls it every loop
 *   CONTROLS           what commands call: speed, feed, mode, status
 *   TARGETING          this season's maths: distance to target, speed for it
 *   UTILITY METHODS    static conversions and checks
 *
 * TARGETING is the part that changes every season. The rest shouldn't need to.
 */
public class Launcher extends SubsystemBase {

    // ============================================================
    //                           SETUP
    // ============================================================

    public enum Mode { IDLE, MANUAL, AUTO }
    public enum SpeedUnits { METERS_PER_SECOND, RADIANS_PER_SECOND }

    private final Iapetus robot;

    private final DcMotorEx frontMotor;
    private final DcMotorEx backMotor;
    private final CRServo feedUpperLeft;
    private final CRServo feedUpperRight;
    private final CRServo feedLowerLeft;
    private final CRServo feedLowerRight;

    /** Who's in charge (for telemetry), and IDLE forces the wheels to 0. */
    private Mode mode;
    private SpeedUnits speedUnits;
    /** Feed servos on or off. periodic() writes it every loop. */
    private boolean feeding;
    /** Target wheel surface speed, m/s. periodic() turns it into motor velocity. */
    private double linearLaunchSpeed;
    private double angularLaunchSpeed;

    public Launcher(Iapetus robot) {
        this.robot = robot;
        this.mode = Mode.IDLE;
        frontMotor = robot.hardwareMap.get(DcMotorEx.class, Constants.LAUNCHER_MOTOR_FRONT_NAME);
        backMotor = robot.hardwareMap.get(DcMotorEx.class, Constants.LAUNCHER_MOTOR_BACK_NAME);
        feedUpperLeft = robot.hardwareMap.get(CRServo.class, Constants.LAUNCHER_FEED_UPPER_LEFT_NAME);
        feedUpperRight = robot.hardwareMap.get(CRServo.class, Constants.LAUNCHER_FEED_UPPER_RIGHT_NAME);
        feedLowerLeft = robot.hardwareMap.get(CRServo.class, Constants.LAUNCHER_FEED_LOWER_LEFT_NAME);
        feedLowerRight = robot.hardwareMap.get(CRServo.class, Constants.LAUNCHER_FEED_LOWER_RIGHT_NAME);

        frontMotor.setDirection(Constants.LAUNCHER_MOTOR_FRONT_DIRECTION);
        backMotor.setDirection(Constants.LAUNCHER_MOTOR_BACK_DIRECTION);
        feedUpperLeft.setDirection(Constants.LAUNCHER_FEED_SERVO_DIRECTION);
        feedUpperRight.setDirection(Constants.LAUNCHER_FEED_SERVO_DIRECTION);
        feedLowerLeft.setDirection(Constants.LAUNCHER_FEED_SERVO_DIRECTION);
        feedLowerRight.setDirection(Constants.LAUNCHER_FEED_SERVO_DIRECTION);
    }

    // ============================================================
    //                      STANDARD METHODS
    //  Overrides the command framework calls for us. Same in every
    //  subsystem.
    // ============================================================

    /**
     * Called by the scheduler every loop. The only place that writes to the
     * launcher's hardware: it turns linearLaunchSpeed, feeding and mode into motor
     * and servo commands, then reports on telemetry.
     */
    @Override
    public void periodic() {
        // Constantly set the wheels' velocities, even to stop them: skip the write and they
        // keep spinning at whatever velocity they were last told. linearLaunchSpeed is in METERS/SEC,
        // and is converted to RADIANS/SEC and fed to the setVelocity() method.
        double frontMotorSpeed = (mode == Mode.IDLE) ? 0 : wheelTarget(Constants.FRONT_WHEEL_RADIUS);
        double backMotorSpeed  = (mode == Mode.IDLE) ? 0 : wheelTarget(Constants.BACK_WHEEL_RADIUS);
        frontMotor.setVelocity(frontMotorSpeed, AngleUnit.RADIANS);
        backMotor.setVelocity(backMotorSpeed, AngleUnit.RADIANS);

        // Same for the feed servos — continuous servos keep turning at the
        // last power they were given, so the "stop" command must be explicitly given.
        double feedPower = feeding ? 1 : 0;
        feedUpperLeft.setPower(feedPower);
        feedLowerLeft.setPower(feedPower);
        feedUpperRight.setPower(-feedPower);
        feedLowerRight.setPower(-feedPower);

        // Report each wheel rather than an average: if they disagree, that's the news.
        robot.sensors.addTelemetry("═══ Launcher ═══", "");
        robot.sensors.addTelemetry("Launcher mode", "%s%s", mode, feeding ? " + FEEDING" : "");
        robot.sensors.addTelemetry("Launcher RPM", "front %.0f / back %.0f",
                toRpm(frontMotor.getVelocity(AngleUnit.RADIANS)),
                toRpm(backMotor.getVelocity(AngleUnit.RADIANS)));
        robot.sensors.addTelemetry("Launcher ready", isAtSpeed() ? "YES" : "NO");
        reportTarget();
    }

    /**
     * Always on: which basket we'd aim at right now, and why. Drive around and
     * watch it change, so you can check the choice before pressing X.
     */
    private void reportTarget() {
        if (robot.drive == null) return;
        Pose here = robot.drive.getPose();
        String name = robot.sensors.getOurTargetName();
        robot.sensors.addTelemetry("═══ Target ═══", "");
        robot.sensors.addTelemetry("Target", "%s  (we're %s, robot y = %.0f\" → %s half)",
                name, robot.isRed ? "RED" : "BLUE", here.y(), here.y() < 72 ? "audience" : "scoring");
        double[] spot = hivePosition(name);
        if (spot == null || Double.isNaN(spot[0]) || Double.isNaN(spot[1])) {
            robot.sensors.addTelemetry("Target spot", "UNKNOWN (no position in Constants)");
            return;
        }
        robot.sensors.addTelemetry("Target spot", "x %.1f, y %.1f  (%.0f\" away)",
                spot[0], spot[1], distanceToTarget());
        robot.sensors.addTelemetry("Face it at", "%.0f°  (robot now %.0f°)",
                toDegrees360(bearingToTarget()), toDegrees360(here.heading()));
    }

    // ============================================================
    //                          CONTROLS
    // ============================================================

    // ---- Speed ----

    /**
     * Teleop: 0 (stopped) to Tunables.LAUNCHER_MAX_POWER. Out-of-range values
     * are ignored and reported on telemetry rather than thrown.
     */
    public void setLaunchPower(double launchPower) {
        if (launchPower < 0 || launchPower > Tunables.LAUNCHER_MAX_POWER) {
            robot.sensors.addTelemetry("Illegal launch power", "%.2f", launchPower);
            return;
        }
        this.angularLaunchSpeed = powerToLaunchSpeed(launchPower);
        speedUnits = SpeedUnits.RADIANS_PER_SECOND;
    }

    /** Auto: wheel surface speed, m/s. Clamped to 0..maxLaunchSpeed(). */
    public void setLaunchSpeed(double launchSpeed, boolean isAngular) {
        if (isAngular) {
            angularLaunchSpeed = launchSpeed;
            speedUnits = SpeedUnits.RADIANS_PER_SECOND;
        } else {
            linearLaunchSpeed = Math.max(0, Math.min(launchSpeed, maxLaunchSpeed(false)));
            speedUnits = SpeedUnits.METERS_PER_SECOND;
        }
    }

    /** The speed we're aiming for, m/s, after clamping. */
    public double getLaunchSpeed(boolean isAngular) {
        if (isAngular) return angularLaunchSpeed;
        return linearLaunchSpeed;
    }

    // ---- Feed ----

    /** Feed servos on (true) or off (false). Takes effect in the next periodic(). */
    public void setFeeding(boolean feeding) {
        this.feeding = feeding;
    }

    /** Flip the feed servos: on if they were off, off if they were on. */
    public void toggleFeed() {
        feeding = !feeding;
    }

    // ---- Mode and stopping ----

    /**
     * Say who's in charge: MANUAL (the trigger), AUTO (a command such as
     * LaunchDynamic) or IDLE (stopped). Shown on telemetry; IDLE also forces
     * the wheels to 0 in periodic(), whatever linearLaunchSpeed says.
     */
    public void setMode(Mode mode) {
        this.mode = mode;
    }

    /** Wheels and feed off. Whoever owns the launcher next starts from stopped. */
    public void stopAll() {
        this.mode = Mode.IDLE;
        feeding = false;
        linearLaunchSpeed = 0;
        angularLaunchSpeed = 0;
    }

    // ---- Status ----

    /** Both wheels within Tunables.LAUNCHER_SPEED_TOLERANCE of target. False when stopped. */
    public boolean isAtSpeed() {
        double front = wheelTarget(Constants.FRONT_WHEEL_RADIUS);
        double back = wheelTarget(Constants.BACK_WHEEL_RADIUS);
        if (mode == Mode.IDLE || front <= 0) return false;
        return nearTarget(frontMotor, front) && nearTarget(backMotor, back);
    }

    /**
     * What one wheel should spin at, rad/s, in whichever unit was set last:
     * the trigger sets rad/s directly, LaunchDynamic sets m/s (÷ radius).
     * periodic() and isAtSpeed() both use this, so they can't disagree.
     */
    private double wheelTarget(double wheelRadius) {
        return (speedUnits == SpeedUnits.RADIANS_PER_SECOND)
                ? angularLaunchSpeed
                : linearLaunchSpeed / wheelRadius;
    }

    // ============================================================
    //                    TARGETING (BIOBUZZ)
    // ============================================================

    /**
     * Inches from the robot's centre to the cell we should shoot at, from
     * odometry alone (no camera).
     *
     * Knows our alliance and our half of the field: each Hive is a teeter-
     * totter with a cell at each end, and which end we shoot at depends on
     * which half we're on. Sensors.getOurTargetName() makes that choice
     * (robot.isRed, and y below or above 72); the positions are in Constants.
     *
     * NaN if that cell's position isn't measured yet.
     */
    public double distanceToTarget() {
        double[] hive = hivePosition(robot.sensors.getOurTargetName());
        if (hive == null) return Double.NaN;
        Pose here = robot.drive.getPose();
        return Math.hypot(hive[0] - here.x(), hive[1] - here.y());   // NaN in, NaN out
    }

    /** Field heading (radians, Pedro frame) from the robot's centre to that cell. NaN if unknown. */
    public double bearingToTarget() {
        double[] hive = hivePosition(robot.sensors.getOurTargetName());
        if (hive == null) return Double.NaN;
        Pose here = robot.drive.getPose();
        return Math.atan2(hive[1] - here.y(), hive[0] - here.x());
    }

    /**
     * Launch speed (m/s) the projectile maths says reaches the Hive opening
     * from {@code rangeInches} away, or 0 if no speed can at this angle.
     * Uncorrected: multiply by Tunables.LAUNCH_SPEED_SCALE for the real wheel speed.
     */
    public static double physicsSpeed(double rangeInches) {
        double xDistance = DistanceUnit.INCH.toMeters(rangeInches);
        double yDistance = (Constants.HIVE_OPENING_ELEVATION - Constants.LAUNCHER_ELEVATION);

        // Launch angle in radians (physics functions use radians)
        double theta = Constants.SHOOTING_ANGLE;

        // ────────────────────────────────────────────────────────────
        // PROJECTILE MOTION FORMULA
        // ────────────────────────────────────────────────────────────
        //
        // This is the rearranged projectile motion equation solving for v₀²:
        //
        //   v₀² = gx² / (2 * (x tan(θ) - y) * cos²(θ))
        //
        // Then:
        //   v₀ = (x / cos(θ)) * √(g / (2 * (x tan(θ) - y)))
        //
        // The "inside" variable holds the expression under the square root:
        //   inside = g / (2 * (x tan(θ) - y))
        // And "outside" holds the rest:
        //   outside = x / cos(θ)
        //
        // Then v₀ = (outside) * √(inside).

        double tanTheta = Math.tan(theta);
        double cosTheta = Math.cos(theta);

        // Denominator: 2 * (x tan(θ) - y)
        double denominator = 2 * (xDistance * tanTheta - yDistance);

        // Inside = g / denominator:
        double inside = Constants.GRAVITY / denominator;

        // Outside = x / cos(θ):
        double outside = xDistance / cosTheta;

        // ────────────────────────────────────────────────────────────
        // SAFETY CHECK
        // ────────────────────────────────────────────────────────────

        // If 'inside' is negative (or infinite), the target is unreachable at
        // this distance — it would take an imaginary velocity. 0 = no shot.
        if (inside < 0 || Double.isInfinite(inside)) return 0;

        // v₀ = outside · √(inside), in m/s
        return outside * Math.sqrt(inside);
    }

    /** A target cell's opening, {x, y} in the Pedro frame (inches), or null for an unknown name. */
    private static double[] hivePosition(String name) {
        if (Constants.RED_SCORING_HIVE.equals(name))
            return new double[] { Constants.RED_HIVE_X, Constants.SCORING_HIVE_Y };
        if (Constants.RED_AUDIENCE_HIVE.equals(name))
            return new double[] { Constants.RED_HIVE_X, Constants.AUDIENCE_HIVE_Y };
        if (Constants.BLUE_AUDIENCE_HIVE.equals(name))
            return new double[] { Constants.BLUE_HIVE_X, Constants.AUDIENCE_HIVE_Y };
        if (Constants.BLUE_SCORING_HIVE.equals(name))
            return new double[] { Constants.BLUE_HIVE_X, Constants.SCORING_HIVE_Y };
        return null;
    }

    // ============================================================
    //                      UTILITY METHODS
    //  Static helpers: unit conversions and checks. No state.
    // ============================================================

    /**
     * Calculate the launch speed (wheel surface speed, m/s) for a launch
     * power, clamped between 0 and Tunables.LAUNCHER_MAX_POWER.
     * LAUNCH_SPEED_PER_POWER is already m/s, so no radius here: the radius
     * only comes in when setting each motor's velocity (speed / radius).
     */
    public static double powerToLaunchSpeed(double power) {
        power = Math.max(0, Math.min(power, Tunables.LAUNCHER_MAX_POWER));
        return power * Constants.LAUNCH_SPEED_PER_POWER;
    }

    /** The fastest the launcher may go, at LAUNCHER_MAX_POWER: rad/s if isAngular, else m/s. */
    public static double maxLaunchSpeed(boolean isAngular) {
        double speed = powerToLaunchSpeed(Tunables.LAUNCHER_MAX_POWER);
        return isAngular ? speed : speed * Constants.FRONT_WHEEL_RADIUS;
    }

    private static boolean nearTarget(DcMotorEx motor, double targetRadPerSec) {
        double actual = motor.getVelocity(AngleUnit.RADIANS);
        return Math.abs(actual - targetRadPerSec) <= Tunables.LAUNCHER_SPEED_TOLERANCE * targetRadPerSec;
    }

    private static double toRpm(double radPerSec) {
        return radPerSec * 60 / (2 * Math.PI);
    }

    /** Radians → degrees, 0 to 360, for telemetry people can read at a glance. */
    public static double toDegrees360(double radians) {
        double deg = Math.toDegrees(radians) % 360;
        return deg < 0 ? deg + 360 : deg;
    }
}
