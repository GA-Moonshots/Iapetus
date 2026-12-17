package org.firstinspires.ftc.teamcode.subsystems;

import com.bylazar.field.FieldManager;
import com.bylazar.field.PanelsField;
import com.bylazar.field.Style;
import com.pedropathing.follower.Follower;
import com.pedropathing.follower.ManualDrive;
import com.pedropathing.math.Pose;
import com.pedropathing.utils.Angle;
import com.qualcomm.hardware.rev.RevHubOrientationOnRobot;
import com.qualcomm.robotcore.hardware.IMU;
import com.seattlesolvers.solverslib.command.SubsystemBase;

import org.firstinspires.ftc.teamcode.Iapetus;
import org.firstinspires.ftc.teamcode.utils.Constants;
import org.firstinspires.ftc.teamcode.utils.Tunables;

import java.util.ArrayDeque;

/**
 * ╔═══════════════════════════════════════════════════════════════════════════╗
 * ║                        PEDRO DRIVE SUBSYSTEM                              ║
 * ║                                                                           ║
 * ║  Mecanum drivetrain + Pedro Pathing. We run mecanum every year, so        ║
 * ║  this file survives the season rollover. Tune it, don't rewrite it.       ║
 * ║                                                                           ║
 * ║  Features:                                                                ║
 * ║    • Field-centric and robot-centric drive                                ║
 * ║    • Pedro Pathing localization (Pinpoint odometry)                       ║
 * ║    • Slow mode for precision                                              ║
 * ║    • Live robot + breadcrumb trail drawn to the Panels dashboard          ║
 * ║    • Every number it uses lives in Constants.java                         ║
 * ╚═══════════════════════════════════════════════════════════════════════════╝
 */
public class PedroDrive extends SubsystemBase {

    // ============================================================
    //                     CORE COMPONENTS
    // ============================================================

    private final Iapetus robot;

    /**
     * Pedro's follower: localization, path following, AND the motors. Pedro 3
     * owns the wheels outright — it remembers the last power it sent each one
     * and skips writes that haven't changed. Set a drive motor's power behind
     * its back and that memory goes stale: the robot ignores the next command
     * that happens to match. So nothing in this file touches a motor directly.
     */
    public final Follower follower;

    private final IMU imu;

    // ============================================================
    //                    DRIVE CONFIGURATION
    // ============================================================

    private boolean fieldCentric = Constants.DEFAULT_FIELD_CENTRIC;

    // ============================================================
    //                    DASHBOARD DRAWING
    // ============================================================
    //
    //  Panels' canvas and Pedro's field are NOT the same coordinate system.
    //
    //     Pedro:  0..144 inches, origin at a CORNER, 0 rad = +X
    //     Panels: origin at the field CENTRE
    //
    //  The bridge is a preset, and it is not a small adjustment:
    //
    //     offsetX -72, offsetY -72, rotation 90°, flipY true
    //
    //  A shift, a rotation, AND a mirror. If the preset picked in the Panels UI
    //  doesn't match the one we push from code, hovering the map hands you a
    //  number in a different frame than the robot drives in — self-consistent,
    //  and completely wrong. That's why we pin it here instead of trusting the
    //  dropdown, and why drawFrameMarkers() exists. See docs/coordinates.md.

    private static final double ROBOT_RADIUS = 9.0;
    private static final Style RED_ROBOT   = new Style("", "#EF5350", 3.0);
    private static final Style BLUE_ROBOT  = new Style("", "#42A5F5", 3.0);
    private static final Style BREADCRUMBS = new Style("", "#81C784", 2.0);
    private static final Style TARGET      = new Style("", "#FFB300", 2.0);
    private static final Style AXIS_X      = new Style("", "#E53935", 3.0);  // +X, red
    private static final Style AXIS_Y      = new Style("", "#43A047", 3.0);  // +Y, green
    private static final Style LANDMARK    = new Style("", "#9E9E9E", 2.0);

    private FieldManager panels;
    private boolean drawingEnabled = true;

    /**
     * Why drawing switched itself off, if it did. A blank map with no
     * explanation sends people hunting a localization bug that isn't there,
     * so Sensors puts this on telemetry.
     */
    private String drawingDisabledReason = null;

    /** Where the active command is trying to go. Null when nothing is driving. */
    private Pose targetPose = null;

    /** Where we've been. Pedro 2 kept this for us; Pedro 3 doesn't, so we do. */
    private static final int BREADCRUMB_LIMIT = 200;
    private static final double BREADCRUMB_SPACING_INCHES = 1.0;
    private final ArrayDeque<Pose> breadcrumbs = new ArrayDeque<>();

    /**
     * Every loop's pose with when it was measured, for looking back at where
     * we were when a camera frame was taken. Breadcrumbs can't do this: they're
     * spaced by distance, and a turn in place drops none.
     */
    private static final long POSE_HISTORY_NANOS = 500_000_000L;
    private final ArrayDeque<Stamped> poseHistory = new ArrayDeque<>();

    /** The last pose the Pinpoint really reported. See getLastRealPose(). */
    private Pose lastRealPose;

    private static final class Stamped {
        final long nanos;
        final Pose pose;
        Stamped(long nanos, Pose pose) { this.nanos = nanos; this.pose = pose; }
    }

    // ============================================================
    //                        CONSTRUCTOR
    // ============================================================

    /**
     * @param robot     the robot that owns this subsystem
     * @param startPose where we're telling the robot it currently is. Auto sets
     *                  this from the alliance; TeleOp inherits whatever Auto
     *                  left behind (or a default if Auto never ran).
     */
    public PedroDrive(Iapetus robot, Pose startPose) {
        this.robot = robot;

        // ============ IMU ============
        imu = robot.hardwareMap.get(IMU.class, Constants.IMU_NAME);
        imu.initialize(new IMU.Parameters(new RevHubOrientationOnRobot(
                Constants.IMU_LOGO_DIRECTION,
                Constants.IMU_USB_DIRECTION
        )));

        // ============ Pedro ============
        // Motors, directions, and brake mode all come from Constants.drivetrainConfig.
        follower = Constants.createFollower(robot.hardwareMap);
        follower.setPose(startPose);
        lastRealPose = startPose;

        // ============ Dashboard ============
        try {
            panels = PanelsField.INSTANCE.getField();
            // Pin the frame in code. Do not rely on the dashboard dropdown.
            panels.setOffsets(PanelsField.INSTANCE.getPresets().getPEDRO_PATHING());
        } catch (Exception e) {
            // No dashboard? Fine. Drawing is a luxury; driving is not.
            disableDrawing("no dashboard at startup: " + e.getClass().getSimpleName());
        }
    }

    // ============================================================
    //                    PERIODIC
    // ============================================================

    @Override
    public void periodic() {
        // Pedro's update: reads the Pinpoint, plans for the time since the last
        // call, and writes the wheels. EXACTLY ONCE PER LOOP. Zero times and
        // nothing moves. Twice isn't twice as far (each call only counts the
        // change since the one before); it's a second sensor read, and on
        // dead-wheel odometry a velocity measured over a millisecond.
        follower.update();

        rememberPose();
        dropBreadcrumb();
        draw();
        addTelemetry();
    }

    // ============================================================
    //                    DRIVE CONTROL
    // ============================================================

    /**
     * Mecanum teleop drive. All three inputs are -1.0 to 1.0.
     *
     * @param forward +1 is away from the driver
     * @param strafe  +1 is left
     * @param turn    +1 is counter-clockwise
     */
    public void drive(double forward, double strafe, double turn) {

        double speed = getDriveSpeed();
        forward *= speed;
        strafe  *= speed;
        turn    *= speed;

        if (fieldCentric) {
            // Rotates the stick by our heading, so "up" means "away from the driver".
            follower.manual(ManualDrive.fieldCentric(forward, strafe, turn, getPose().heading()));
        } else {
            follower.manual(forward, strafe, turn);
        }
    }

    /**
     * Everything stops. Right now. Also drops any path or hold — the follower
     * goes idle until someone gives it a new job.
     */
    public void stop() {
        follower.stop();
    }

    /**
     * Fight to stay right here: bumped, the robot drives back. Any stick
     * movement ends it, because follower.manual() drops a hold.
     */
    public void holdCurrent() {
        follower.hold(getPose());
        follower.algorithm().reset();
    }

    // ============================================================
    //                    LOCALIZATION
    // ============================================================

    public Pose getPose() {
        return follower.pose();
    }

    /**
     * Where we are, ignoring failed sensor reads. Use this in an OpMode's end().
     *
     * Pressing STOP can cut off a Pinpoint read halfway. The SDK then returns
     * all zeros instead of an error, so getPose() says (0, 0) in end().
     */
    public Pose getLastRealPose() {
        return lastRealPose;
    }

    /** Teleport the robot's *belief* about where it is (e.g. after an AprilTag fix). */
    public void setPose(Pose newPose) {
        follower.setPose(newPose);
        lastRealPose = newPose;
        poseHistory.clear();   // the old poses were in a frame we just left
    }

    /**
     * Heading wrapped to [-π, π].
     *
     * CRITICAL: Pedro thinks in RADIANS. Math.PI is 180°. If you hand it
     * degrees it will not complain — it will just drive somewhere surprising.
     */
    public double getNormalizedHeading() {
        // Pedro 3 stores headings as 0..2π, so 350° and -10° are the same pose
        // but not the same number. Humans want the signed one.
        return Angle.normalizeSigned(getPose().heading());
    }

    /**
     * Where we were at a past System.nanoTime(): the newest remembered pose
     * no later than that. Older than the history reaches → the oldest we have;
     * nothing remembered yet → where we are now.
     */
    public Pose poseAt(long nanos) {
        Pose best = null;
        for (Stamped s : poseHistory) {
            if (s.nanos > nanos) break;
            best = s.pose;
        }
        if (best != null) return best;
        return poseHistory.isEmpty() ? getPose() : poseHistory.peekFirst().pose;
    }

    /**
     * Turn in place to face {@code radians}. Pedro 3 has no turn(): it holds
     * where we're standing with a new heading, and that IS a turn.
     */
    public void turnTo(double radians) {
        follower.hold(getPose().withHeading(radians));
        follower.algorithm().reset();   // hold() doesn't clear the last move's controllers; this does
    }

    /**
     * Facing within {@code degrees} of {@code radians}, and not still swinging
     * through it? Don't use follower.isBusy() for turns — while holding, it
     * goes false after Foresight's timeoutConstraint whether we've arrived or not.
     */
    public boolean isFacing(double radians, double degrees) {
        double errorDeg = Math.toDegrees(Angle.error(getPose().heading(), radians));
        return Math.abs(errorDeg) < degrees && Math.abs(turnRateDegPerSec()) < degrees * 10;
    }

    /** How fast we're spinning, degrees per second. + = counter-clockwise (left). */
    public double turnRateDegPerSec() {
        return Math.toDegrees(follower.velocity().omega);
    }

    /**
     * Within {@code inches} of the target on both X and Y? Heading is ignored —
     * the path's heading interpolation takes care of that.
     */
    public boolean atPose(Pose target, double inches) {
        Pose current = getPose();
        return Math.abs(target.x() - current.x()) <= inches
                && Math.abs(target.y() - current.y()) <= inches;
    }

    /**
     * "Forward is that way now": call with the robot facing away from the
     * driver. Red drivers face +X (0), blue drivers face −X (π) — using 0 for
     * blue would invert field-centric drive. Keeps position.
     */
    public void resetHeading() {
        imu.resetYaw();
        setPose(getPose().withHeading(robot.isRed ? 0 : Math.PI));
    }

    // ============================================================
    //                    MODES
    // ============================================================

    public void toggleFieldCentric() {
        fieldCentric = !fieldCentric;
    }

    public boolean isFieldCentric() {
        return fieldCentric;
    }

    /** Tunables.DRIVE_SPEED, read fresh so a dashboard edit lands on the next loop. */
    public double getDriveSpeed() {
        return Math.max(Constants.MIN_DRIVE_SPEED,
               Math.min(Constants.MAX_DRIVE_SPEED, Tunables.DRIVE_SPEED));
    }

    // ============================================================
    //                    DRAWING
    // ============================================================

    /**
     * One draw pass per loop. Each piece is switchable from the dashboard via
     * Tunables, so a busy canvas can be thinned without a redeploy.
     */
    private void draw() {
        if (!drawingEnabled || panels == null) return;

        try {
            if (Tunables.SHOW_FRAME_MARKERS) drawFrameMarkers();
            if (Tunables.SHOW_BREADCRUMBS)   drawBreadcrumbs();
            if (Tunables.SHOW_TARGET && targetPose != null) drawTarget(targetPose);
            drawRobot(getPose());
            panels.update();
        } catch (Exception e) {
            disableDrawing("draw failed: " + e.getClass().getSimpleName());
        }
    }

    /**
     * Draws the coordinate frame itself. This is the two-second test for
     * "does Panels agree with Pedro about where (0,0) is?"
     *
     * If the frame is right you should see:
     *   • a grey dot in a field CORNER          (Pedro's 0,0)
     *   • a RED arm running 24" along +X
     *   • a GREEN arm running 24" along +Y
     *   • a grey dot dead centre                (72,72)
     *   • a grey dot in the opposite corner     (144,144)
     *
     * Anything else means the frame is wrong, and every coordinate you write
     * from here is fiction. These draw at fixed coordinates, so they appear
     * even when localization is dead — which makes them the fastest way to
     * tell a drawing problem from a Pinpoint problem.
     */
    private void drawFrameMarkers() {
        panels.setStyle(AXIS_X);
        panels.moveCursor(0, 0);
        panels.line(24, 0);

        panels.setStyle(AXIS_Y);
        panels.moveCursor(0, 0);
        panels.line(0, 24);

        panels.setStyle(LANDMARK);
        panels.moveCursor(0, 0);
        panels.circle(3);
        panels.moveCursor(72, 72);
        panels.circle(3);
        panels.moveCursor(144, 144);
        panels.circle(3);
    }

    /** Circle for the body, line for the nose. Coloured by alliance. */
    private void drawRobot(Pose pose) {
        if (!isSane(pose)) return;

        Style style = robot.isRed ? RED_ROBOT : BLUE_ROBOT;
        panels.setStyle(style);
        panels.moveCursor(pose.x(), pose.y());
        panels.circle(ROBOT_RADIUS);

        double noseX = Math.cos(pose.heading()) * ROBOT_RADIUS;
        double noseY = Math.sin(pose.heading()) * ROBOT_RADIUS;

        panels.setStyle(style);
        panels.moveCursor(pose.x() + noseX / 2, pose.y() + noseY / 2);
        panels.line(pose.x() + noseX, pose.y() + noseY);
    }

    /** Remember where we are and when, every loop. Anything older than POSE_HISTORY_NANOS goes. */
    private void rememberPose() {
        long now = System.nanoTime();
        Pose here = getPose();
        // Exactly (0, 0) is a failed read: our centre can't be in the field's corner.
        boolean failedRead = here.x() == 0 && here.y() == 0;
        if (isSane(here) && !failedRead) lastRealPose = here;

        poseHistory.addLast(new Stamped(now, here));
        while (now - poseHistory.peekFirst().nanos > POSE_HISTORY_NANOS) poseHistory.removeFirst();
    }

    private void dropBreadcrumb() {
        Pose here = getPose();
        if (!isSane(here)) return;
        Pose last = breadcrumbs.peekLast();
        if (last != null && last.distance(here) < BREADCRUMB_SPACING_INCHES) return;

        breadcrumbs.addLast(here);
        if (breadcrumbs.size() > BREADCRUMB_LIMIT) breadcrumbs.removeFirst();
    }

    /** Where we've been this match. */
    private void drawBreadcrumbs() {
        panels.setStyle(BREADCRUMBS);
        Pose previous = null;
        for (Pose crumb : breadcrumbs) {
            if (previous != null) {
                panels.moveCursor(previous.x(), previous.y());
                panels.line(crumb.x(), crumb.y());
            }
            previous = crumb;
        }
    }

    /** Where a command is trying to go, plus a line from where we are. */
    private void drawTarget(Pose target) {
        if (!isSane(target)) return;
        panels.setStyle(TARGET);
        panels.moveCursor(target.x(), target.y());
        panels.circle(ROBOT_RADIUS / 2);

        Pose current = getPose();
        if (isSane(current)) {
            panels.setStyle(TARGET);
            panels.moveCursor(current.x(), current.y());
            panels.line(target.x(), target.y());
        }
    }

    /** An AprilTag we know about, and the line of sight to it. Called by Sensors. */
    public void drawTagSighting(double tagX, double tagY) {
        if (!drawingEnabled || panels == null) return;
        try {
            panels.setStyle(TARGET);
            panels.moveCursor(tagX, tagY);
            panels.rect(4, 4);

            Pose current = getPose();
            if (isSane(current)) {
                panels.moveCursor(current.x(), current.y());
                panels.line(tagX, tagY);
            }
        } catch (Exception e) {
            disableDrawing("tag draw failed: " + e.getClass().getSimpleName());
        }
    }

    /** Commands call this so the dashboard can show intent next to reality. */
    public void setTargetPose(Pose target) {
        this.targetPose = target;
    }

    public void clearTargetPose() {
        this.targetPose = null;
    }

    /** null while drawing is healthy. Sensors reports this. */
    public String drawingDisabledReason() {
        return drawingDisabledReason;
    }

    private void disableDrawing(String why) {
        drawingEnabled = false;
        if (drawingDisabledReason == null) drawingDisabledReason = why;
    }

    /** NaN poses appear when localization is confused; drawing one kills the canvas. */
    private boolean isSane(Pose p) {
        return p != null
                && !Double.isNaN(p.x())
                && !Double.isNaN(p.y())
                && !Double.isNaN(p.heading());
    }

    // ============================================================
    //                    TELEMETRY
    // ============================================================

    private void addTelemetry() {
        Pose pose = getPose();
        robot.sensors.addTelemetry("═══ Drive ═══", "");
        robot.sensors.addTelemetry("Mode", fieldCentric ? "Field-Centric" : "Robot-Centric");
        robot.sensors.addTelemetry("Speed", "%.0f%%", getDriveSpeed() * 100);
        robot.sensors.addTelemetry("Position", "X:%.1f\" Y:%.1f\"", pose.x(), pose.y());
        robot.sensors.addTelemetry("Heading", "%.1f°", Math.toDegrees(getNormalizedHeading()));
        robot.sensors.addTelemetry("Follower", follower.mode().toString());
    }
}
