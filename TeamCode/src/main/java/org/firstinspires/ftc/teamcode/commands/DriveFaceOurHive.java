package org.firstinspires.ftc.teamcode.commands;

import com.pedropathing.utils.Angle;

import org.firstinspires.ftc.robotcore.external.navigation.AngleUnit;
import org.firstinspires.ftc.teamcode.Iapetus;
import org.firstinspires.ftc.teamcode.utils.TagSighting;
import org.firstinspires.ftc.teamcode.utils.Tunables;

/**
 * ╔═══════════════════════════════════════════════════════════════════════════╗
 * ║                        FACE A TARGET                                      ║
 * ║                                                                           ║
 * ║  "Point at that." Picks the nearest target the camera is tracking,        ║
 * ║  locks onto it, and turns until the nose is on it.                        ║
 * ╚═══════════════════════════════════════════════════════════════════════════╝
 *
 *
 */
public class DriveFaceOurHive extends DriveAbstract {

    /** Field heading to face, radians. NaN = we don't know where the Hive is. */
    private double targetRadians;

    public DriveFaceOurHive(Iapetus robot, double timeoutSeconds) {
        super(robot, timeoutSeconds);
    }

    @Override
    public void initialize() {
        patience.start();   // Timing.Timer starts paused: without this it never times out
        // bearingToTarget() is already a FIELD heading in radians: turn TO it, not BY it.
        targetRadians = robot.launcher.bearingToTarget();
        if (!Double.isNaN(targetRadians)) robot.drive.turnTo(targetRadians);
    }

    @Override
    public boolean isFinished() {
        return Double.isNaN(targetRadians)
                || robot.drive.isFacing(targetRadians, Tunables.HEADING_TOLERANCE_DEG)
                || patience.done();
    }

    @Override
    public void end(boolean interrupted) {
        standardCleanup();
    }
}
