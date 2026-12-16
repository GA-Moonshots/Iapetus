package org.firstinspires.ftc.teamcode.commands;

import com.qualcomm.robotcore.util.ElapsedTime;

import org.firstinspires.ftc.teamcode.Iapetus;
import org.firstinspires.ftc.teamcode.subsystems.Launcher;
import org.firstinspires.ftc.teamcode.utils.TagSighting;
import org.firstinspires.ftc.teamcode.utils.Tunables;

/**
 * Aim → spin up → feed → done. The phase timer is a field because execute()
 * runs every loop; a timer created inside it would restart every loop.
 *
 * Speed in auto: always Tunables.AUTO_LAUNCH_SPEED (found with the Launcher
 * Tuner). In teleop it uses range + physics (camera range while
 * SHOT_USE_CAMERA is on). Either way it always takes the shot, falling back
 * to AUTO_LAUNCH_SPEED when there's no range.
 */
public class LaunchDynamic extends LaunchAbstract {

    private enum Phase { AIMING, SPINNING_UP, FEEDING, DONE }

    private Phase phase;
    private final ElapsedTime phaseTimer = new ElapsedTime();
    private boolean usingAutoSpeed;

    /** Why we picked the speed we did. Reported every loop, not just once. */
    private String speedSource;

    public LaunchDynamic(Iapetus robot, double timeoutSeconds) {
        super(robot, timeoutSeconds);
        usingAutoSpeed = false;
        // Claim the intake too, or IntakeManual (its default command)
        // overwrites the -0.4 feed on the next loop. Not in LaunchAbstract:
        // LaunchManual runs all the time and would lock the intake out.
        addRequirements(intake);
    }

    @Override
    public void initialize() {
        patience.start();   // Timing.Timer starts paused: without this it never times out
        phase = Phase.AIMING;
        speedSource = "choosing";
        launcher.setFeeding(false);
        intake.setIntakeSpeed(0);
        launcher.setLaunchSpeed(0, false);
        launcher.setMode(Launcher.Mode.AUTO);
    }

    @Override
    public void execute() {
        switch (phase) {
            case AIMING:
                // Lock the speed in once; the robot isn't moving while it shoots.
                double velocity = chooseSpeed();
                if (velocity > 0 && !Double.isInfinite(velocity)) {
                    launcher.setLaunchSpeed(velocity, usingAutoSpeed);
                    phase = Phase.SPINNING_UP;
                    phaseTimer.reset();
                }
                break;
            case SPINNING_UP:
                // Feed once the wheels are at speed, or after SPINUP_MAX_MS regardless.
                double ms = phaseTimer.milliseconds();
                if (ms >= Tunables.LAUNCHER_FEED_SERVO_WAIT_MS
                        && (launcher.isAtSpeed() || ms >= Tunables.LAUNCHER_SPINUP_MAX_MS)) {
                    launcher.setFeeding(true);
                    intake.setIntakeSpeed(-0.4);
                    phase = Phase.FEEDING;
                    phaseTimer.reset();
                }
                break;
            case FEEDING:
                if (phaseTimer.milliseconds() >= Tunables.LAUNCHER_FEED_SERVO_DURATION_MS) {
                    phase = Phase.DONE;
                }
                break;
            default:
                break;
        }
        robot.sensors.addTelemetry("Launch", "%s  %.1f m/s (%s)",
                phase, launcher.getLaunchSpeed(false), speedSource);
    }

    @Override
    public boolean isFinished() {
        return phase == Phase.DONE || patience.done();
    }

    @Override
    public void end(boolean interrupted) {
        standardCleanup();
        robot.sensors.addTelemetry("Launch",
                interrupted ? "INTERRUPTED" : (phase == Phase.DONE ? "Done" : "TIMED OUT in " + phase));
    }

    /**
     * m/s to launch at. Auto: always the tuned speed. Teleop: range + physics,
     * with range from odometry or the camera (Tunables.SHOT_USE_CAMERA).
     * No range, or no shot from that range: the tuned speed.
     */
    private double chooseSpeed() {
        if (robot.mode == Iapetus.Mode.AUTONOMOUS) {
            speedSource = "AUTO_LAUNCH_SPEED";
            usingAutoSpeed = true;
            return Launcher.powerToLaunchSpeed(Tunables.LAUNCHER_AUTO_POWER);
        }

        String from;
        double range;
        if (Tunables.SHOT_USE_CAMERA) {
            from = "camera";
            TagSighting hive = robot.sensors.getOurTarget();
            range = (hive == null) ? Double.NaN : hive.range();
        } else {
            from = "odometry";
            range = launcher.distanceToTarget();
        }

        if (!Double.isNaN(range)) {
            double speed = Launcher.physicsSpeed(range) * Tunables.LAUNCH_SPEED_SCALE;
            if (speed > 0) {
                speedSource = String.format("%s, %.0f\" away", from, range);
                return speed - Tunables.INTAKE_SPEED_CONTRIBUTION;
            }
        }
        speedSource = "no " + from + " range, AUTO_LAUNCH_SPEED";
        usingAutoSpeed = true;
        return Launcher.powerToLaunchSpeed(Tunables.LAUNCHER_AUTO_POWER);
    }
}
