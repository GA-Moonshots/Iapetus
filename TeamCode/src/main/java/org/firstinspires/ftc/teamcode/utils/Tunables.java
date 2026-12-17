package org.firstinspires.ftc.teamcode.utils;

import com.bylazar.configurables.PanelsConfigurables;
import com.bylazar.configurables.annotations.Configurable;

/**
 * ╔═══════════════════════════════════════════════════════════════════════════╗
 * ║                            TUNABLES                                       ║
 * ║                                                                           ║
 * ║  Numbers you can change from the Panels dashboard WHILE THE ROBOT IS      ║
 * ║  RUNNING. Edit, watch, edit again — no rebuild, no redeploy.              ║
 * ╚═══════════════════════════════════════════════════════════════════════════╝
 *
 * Why this is separate from Constants:
 *
 *   Constants  = things that must not change mid-match. Hardware names, motor
 *                directions, the follower configuration. They're `final`, and
 *                `final` is exactly what makes them safe.
 *   Tunables   = things read fresh every loop, where twiddling a number and
 *                watching the robot respond is the fastest way to find the
 *                right value.
 *
 * Panels can only edit non-final statics, so nothing here is final. That's the
 * trade: convenience in exchange for the compiler no longer protecting you.
 * Don't move a hardware name in here to save a redeploy.
 *
 * These reset to the values below on every restart — the dashboard doesn't
 * write your code. Found a keeper? Type it in here and commit it.
 *
 * Drivetrain PIDs are NOT here: the `Tuning` OpMode already tunes those live,
 * and having two places to edit the same number is how you lose an afternoon.
 */
@Configurable
public class Tunables {

    // ---- Driver feel ----

    /** Held right bumper. Lower = finer control. */
    public static double SLOW_MODE_MULTIPLIER = 0.5;

    /** Sticks never truly centre. Ignore noise below this. */
    public static double INPUT_THRESHOLD = 0.1;

    /**
     * Global speed cap. Drop it for a nervous driver or a top-heavy robot.
     * Clamped to Constants.MIN/MAX_DRIVE_SPEED, so a typo can't zero the wheels.
     */
    public static double DRIVE_SPEED = 1.0;

    /**
     * Sticks still this long (ms) and Drive holds its spot: bumped, the robot
     * drives back. Long enough to brake to a stop first, or the hold drags the
     * robot back to where the sticks were let go.
     */
    public static double HOLD_DELAY_MS = 300;

    // ---- Autonomous ----

    /** How close (inches) counts as "arrived" for a path command. */
    public static double POSE_TOLERANCE = 0.5;

    /** How close (degrees) counts as "facing it" for a turn command. */
    public static double HEADING_TOLERANCE_DEG = 1.0;

    // ---- Launcher / Intake ----

    /** Maximum allowed launcher power. */
    public static double LAUNCHER_MAX_POWER = 0.8;

    public static double LAUNCHER_MAX_MANUAL_POWER = 0.69;

    public static double LAUNCHER_AUTO_POWER = 0.72;

    /** Maximum allowed intake power. */
    public static double INTAKE_MAX_POWER = 0.8;

    /** Auto: minimum spin-up before feeding, even if the wheels report ready. */
    public static int LAUNCHER_FEED_SERVO_WAIT_MS = 1000;

    /** Auto: feed anyway after this long, in case the wheels never quite reach target. */
    public static int LAUNCHER_SPINUP_MAX_MS = 1500;

    /** Auto: how long the feed servos run. Must be long enough to empty every preload. */
    public static int LAUNCHER_FEED_SERVO_DURATION_MS = 1000;

    /** "At speed" = each wheel within this fraction of its target (0.10 = 10%). */
    public static double LAUNCHER_SPEED_TOLERANCE = 0.02;

    /**
     * Auto shot speed, m/s. Auto shoots from the same spots every time, so one
     * tuned number is the reliable choice. Starting estimate: ~80% of teleop's
     * full trigger (0.65 × 30 = 19.5 m/s). Tune with the Launcher Tuner OpMode.
     */
    public static double AUTO_LAUNCH_SPEED = 22.0;

    /**
     * Teleop range shots: true = range from the camera, false = range from
     * odometry (not written yet). Auto always uses AUTO_LAUNCH_SPEED.
     * Tune LAUNCH_SPEED_SCALE before relying on either.
     */
    public static boolean SHOT_USE_CAMERA = false;

    /** Physics correction (real ÷ predicted), from the Launcher Tuner. */
    public static double LAUNCH_SPEED_SCALE = 1.0;

    public static double INTAKE_SPEED_CONTRIBUTION = 3.0;


    // ---- Dashboard drawing ----

    /** Draw the coordinate frame markers. Leave on until you trust the frame. */
    public static boolean SHOW_FRAME_MARKERS = true;

    /** Draw where commands are trying to go. */
    public static boolean SHOW_TARGET = true;

    /** Trail of where we've been. Turn off if the canvas gets busy. */
    public static boolean SHOW_BREADCRUMBS = true;

    /** Draw the targets the camera is tracking, where it thinks they are. */
    public static boolean SHOW_TAGS = true;

    // ---- Vision ----

    /**
     * How long a tag stays "known" after it leaves view, in ms. Longer rides
     * out an arm briefly blocking the camera; shorter reacts faster to an
     * object that's been moved. We store the field position, so driving
     * doesn't make a remembered tag wrong. Someone moving the object does.
     */
    public static double TAG_MEMORY_MS = 500;

    /**
     * Work out where the ROBOT is from fixed tags, and report it without
     * touching odometry. Only useful in a game with tags bolted to the field.
     */
    public static boolean TAG_LOCALIZATION = false;

    /**
     * ...and let that answer overwrite odometry. Implies TAG_LOCALIZATION.
     *
     * OFF until proven. A tag that moved still looks perfectly confident; it
     * just drags odometry toward where the tag used to be, inside the jump
     * limit, with no error anywhere. Turn this on only for tags you've shown
     * stay put (CameraCalibration, at a few spots).
     */
    public static boolean VISION_CORRECTIONS_ENABLED = false;

    // ============================================================

    /**
     * Ask Panels to sync this class with whatever the dashboard is showing.
     * Called once when the robot is built.
     *
     * NOT YET VERIFIED ON HARDWARE. The dashboard is expected to write these
     * fields directly as you edit them, with this call acting as the initial
     * sync — that's how the Tuning OpMode uses it. If you edit a value on the
     * dashboard and the robot ignores you, this is the first thing to suspect:
     * try calling refresh() every loop from Sensors.periodic() and see whether
     * that fixes it. If it does, say so in docs/issue-log.md so the next
     * person doesn't have to work it out again.
     */
    public static void refresh() {
        try {
            PanelsConfigurables.INSTANCE.refreshClass(new Tunables());
        } catch (Exception e) {
            // No dashboard connected. The defaults above still apply.
        }
    }
}
