package org.firstinspires.ftc.teamcode.utils;

import com.pedropathing.math.Pose;
import com.qualcomm.robotcore.eventloop.opmode.Autonomous;
import com.seattlesolvers.solverslib.command.CommandOpMode;

import org.firstinspires.ftc.teamcode.Iapetus;

/**
 *  █████╗ ██╗   ██╗████████╗ ██████╗
 * ██╔══██╗██║   ██║╚══██╔══╝██╔═══██╗
 * ███████║██║   ██║   ██║   ██║   ██║
 * ██╔══██║██║   ██║   ██║   ██║   ██║
 * ██║  ██║╚██████╔╝   ██║   ╚██████╔╝
 * ╚═╝  ╚═╝ ╚═════╝    ╚═╝    ╚═════╝
 *            M c A U T T Y
 *
 * Thirty seconds, no driver, no second chances.
 *
 * Alliance and start position are picked on the Driver Station BEFORE start —
 * that's what initialize_loop() is for. Read the prompts on the DS screen.
 */
@Autonomous(name = "Auto McAutty", group = "Competition")
public class AutoMcAutty extends CommandOpMode {

    private Iapetus robot;
    private boolean started = false;

    // Chosen during init, before the match clock starts.
    private boolean isRed = true;
    private boolean facingOpp = true;
    private enum StartType { FACING_OPP, FACING_FLOWER, NEAR_PARK }
    private int startTypeIndex;
    private boolean shootFirst = true;   // false = park only, e.g. when a partner takes our shot
    private double autoDelaySecs = 0.0;

    @Override
    public void initialize() {
        // Build now, not after START: a missing device or bad config fails
        // here, where you can see it, and the camera gets time to warm up.
        // The real alliance and start pose are applied at START.
        robot = new Iapetus(this, isRed, autoDelaySecs, startingPose());
    }

    /** Runs repeatedly between INIT and START. Where the drive team answers. */
    @Override
    public void initialize_loop() {
        // SET, never toggle. This runs hundreds of times a second, so a toggle
        // flips on every loop the button is held and lands wherever it lands.
        if (gamepad1.xWasPressed())                         isRed = false;
        if (gamepad1.bWasPressed())                         isRed = true;
        if (gamepad1.yWasPressed())                         shootFirst = true;
        if (gamepad1.aWasPressed())                         shootFirst = false;
        if (gamepad1.leftBumperWasPressed())    startTypeIndex--;
        if (gamepad1.rightBumperWasPressed())   startTypeIndex++;
        // Rounded to tenths, or three presses of 0.1 show up as 0.30000000000000004.
        if (gamepad1.dpadUpWasPressed())        autoDelaySecs = Math.round(Math.min(autoDelaySecs + 0.1, 30) * 10) / 10.0;
        if (gamepad1.dpadDownWasPressed())      autoDelaySecs = Math.round(Math.max(autoDelaySecs - 0.1, 0) * 10) / 10.0;

        telemetry.addData("Alliance", isRed ? "RED" : "BLUE");
        telemetry.addData("Position", StartType.values()[startTypeSlot()]);
        telemetry.addData("Plan", shootFirst ? "SHOOT, then PARK" : "PARK ONLY (no shooting)");
        telemetry.addData("Delay", "%.1f s", autoDelaySecs);
        telemetry.addData("Controls", "X = BLUE, B = RED, Y = SHOOT FIRST, A = PARK ONLY");
        telemetry.addData("Controls", "LEFT/RIGHT BUMPER = TOGGLE START TYPE");
        telemetry.addData("Controls", "DPAD UP = +0.1 s DELAY, DPAD DOWN = -0.1 s DELAY");
        telemetry.addData("Ready?", "Press START when this looks right");
        telemetry.update();
    }

    @Override
    public void run() {
        // First loop after START: the choices above are final now.
        if (!started) {
            robot.setStart(isRed, shootFirst, autoDelaySecs, startingPose());
            robot.initAuto();
            started = true;
        }
        super.run();
    }

    /**
     * Runs when autonomous stops, however it stops. Leaves a note for teleop
     * saying where we ended up and which alliance we're on — otherwise
     * field-centric drive starts from a guess. See PersistentPoseManager.
     * Skipped if auto never started: there's nothing true to hand over.
     * Not getPose(): the stop itself can make that read (0, 0).
     */
    @Override
    public void end() {
        if (started) {
            PersistentPoseManager.save(robot.drive.getLastRealPose(), robot.isRed);
        }
    }

    /**
     * ⚙ TUNE: measure these against the actual field before your first match.
     * Field is 144"x144", origin bottom-left, 0 rad points right (+X).
     */
    private Pose startingPose() {
        if (isRed) {
            switch (startTypeSlot()) {
                case 0: return Constants.RED_START_FACING_OPP;
                case 1: return Constants.RED_START_FACING_FLOWER;
                default: return Constants.RED_SHOOT_SCORING;
            }
        }
        switch (startTypeSlot()) {
            case 0: return Constants.BLUE_START_FACING_OPP;
            case 1: return Constants.BLUE_START_FACING_FLOWER;
            default: return Constants.BLUE_SHOOT_AUDIENCE;
        }
    }

    /**
     * 0, 1 or 2, whichever way the bumpers have been pressed. Plain % goes
     * negative after one left-bumper press from the start (-1 % 3 is -1),
     * and values()[-1] crashes init.
     */
    private int startTypeSlot() {
        return Math.floorMod(startTypeIndex, StartType.values().length);
    }
}
