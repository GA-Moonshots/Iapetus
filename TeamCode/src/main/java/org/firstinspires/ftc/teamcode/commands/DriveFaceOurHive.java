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
 * The worked example of using TagSighting. An arm does the same thing with
 * bearingFrom() / elevationFrom() instead of turning the whole robot.
 *
 * Why it aims at the target's FIELD position: the robot-relative angle changes
 * as we turn, so chasing it would mean re-aiming at our own motion. The field
 * position holds still. We only re-aim when the target itself has moved.
 *
 * And only while we're nearly still. Every camera frame is a little late, so
 * mid-spin each one puts the target slightly ahead of us. Re-aim at that and
 * we spin faster, which puts it further ahead: the robot chases until the
 * target leaves the frame. Aim on the press, re-aim once we've slowed down.
 *
 * Nothing in view when it starts? It ends immediately and says so. Guessing
 * is how a robot spins in circles for five seconds.
 */
public class DriveFaceOurHive extends DriveAbstract {

    private double turnDegrees;

    public DriveFaceOurHive(Iapetus robot, double timeoutSeconds) {
        super(robot, timeoutSeconds);
    }

    @Override
    public void initialize() {
        turnDegrees = robot.drive.getPose().heading() + robot.launcher.bearingToTarget();
    }

    @Override
    public void execute() {
        robot.drive.turnTo(AngleUnit.DEGREES.toRadians(turnDegrees));
    }

    @Override
    public boolean isFinished() {
        return patience.done();
    }

    @Override
    public void end(boolean interrupted) {
        standardCleanup();
    }
}
