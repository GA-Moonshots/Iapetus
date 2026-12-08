package org.firstinspires.ftc.teamcode.commands;

import com.pedropathing.utils.Angle;

import org.firstinspires.ftc.robotcore.external.navigation.AngleUnit;
import org.firstinspires.ftc.teamcode.Iapetus;
import org.firstinspires.ftc.teamcode.subsystems.Launcher;
import org.firstinspires.ftc.teamcode.utils.Tunables;

/**
 * ╔═══════════════════════════════════════════════════════════════════════════╗
 * ║                        FACE OUR HIVE                                      ║
 * ║                                                                           ║
 * ║  Turns in place to face the basket we should shoot at. Odometry only:     ║
 * ║  no camera. (The camera version is DriveFaceTarget.)                      ║
 * ╚═══════════════════════════════════════════════════════════════════════════╝
 *
 * Which basket: our alliance's, at the end for the half of the field we're
 * in (Sensors.getOurTargetName()). Where it is: Constants, via
 * Launcher.bearingToTarget(). Both are worked out once, on the press.
 *
 * Telemetry:
 *   "Face Hive"       while turning: the basket, the heading we want, where
 *                     we are now, and how far off.
 *   "Face Hive last"  stays on screen after it ends: arrived, timed out,
 *                     interrupted, or no position to face.
 *   The "Target" block (from Launcher) shows the basket choice live, all the
 *   time, so you can check it before pressing the button.
 */
public class DriveFaceOurHive extends DriveAbstract {

    /** Field heading to face, radians. NaN = we don't know where the Hive is. */
    private double targetRadians;
    /** Which basket we picked on the press, for telemetry. */
    private String targetName;

    public DriveFaceOurHive(Iapetus robot, double timeoutSeconds) {
        super(robot, timeoutSeconds);
    }

    @Override
    public void initialize() {
        patience.start();   // Timing.Timer starts paused: without this it never times out
        targetName = robot.sensors.getOurTargetName();
        // bearingToTarget() is already a FIELD heading in radians: turn TO it, not BY it.
        targetRadians = robot.launcher.bearingToTarget();
        if (!Double.isNaN(targetRadians)) robot.drive.turnTo(targetRadians);
    }

    @Override
    public void execute() {
        if (Double.isNaN(targetRadians)) return;
        robot.sensors.addTelemetry("Face Hive", "%s: want %.0f°, now %.0f°, off by %.1f°",
                targetName, AngleUnit.RADIANS.toDegrees(targetRadians),
                AngleUnit.RADIANS.toDegrees(robot.drive.getPose().heading()), errorDegrees());
    }

    @Override
    public boolean isFinished() {
        return Double.isNaN(targetRadians)
                || robot.drive.isFacing(targetRadians, Tunables.HEADING_TOLERANCE_DEG)
                || patience.done();
    }

    @Override
    public void end(boolean interrupted) {
        if (Double.isNaN(targetRadians)) {
            robot.sensors.setStatus("Face Hive last", "%s: NO POSITION, didn't turn", targetName);
        } else {
            String why;
            if (interrupted) why = "INTERRUPTED";
            else if (robot.drive.isFacing(targetRadians, Tunables.HEADING_TOLERANCE_DEG)) why = "arrived";
            else why = "TIMED OUT";
            robot.sensors.setStatus("Face Hive last", "%s: %s, wanted %.0f°, ended %.1f° off",
                    targetName, why, AngleUnit.RADIANS.toDegrees(targetRadians), errorDegrees());
        }
        standardCleanup();
    }

    /** Degrees still to turn, from Pedro's heading to the target heading. */
    private double errorDegrees() {
        return Math.toDegrees(Angle.error(robot.drive.getPose().heading(), targetRadians));
    }
}
