package org.firstinspires.ftc.teamcode.utils;

import com.pedropathing.math.Pose;
import com.qualcomm.robotcore.eventloop.opmode.TeleOp;
import com.seattlesolvers.solverslib.command.CommandOpMode;

import org.firstinspires.ftc.teamcode.Iapetus;
import org.firstinspires.ftc.robotcore.external.navigation.AngleUnit;

/**
 * ██████╗ ██████╗ ██╗██╗   ██╗███████╗██╗   ██╗
 * ██╔══██╗██╔══██╗██║██║   ██║██╔════╝╚██╗ ██╔╝
 * ██║  ██║██████╔╝██║██║   ██║█████╗   ╚████╔╝
 * ██║  ██║██╔══██╗██║╚██╗ ██╔╝██╔══╝    ╚██╔╝
 * ██████╔╝██║  ██║██║ ╚████╔╝ ███████╗   ██║
 * ╚═════╝ ╚═╝  ╚═╝╚═╝  ╚═══╝  ╚══════╝   ╚═╝
 *              M c D R I V E R S O N
 *
 * The driver-controlled OpMode. Note how little lives here: build the robot,
 * bind the buttons, step back. If this file outgrows one screen, something
 * in it belongs in a Subsystem or a Command instead.
 */
@TeleOp(name = "Drivey McDriverson", group = "Competition")
public class DriveyMcDriverson extends CommandOpMode {

    private Iapetus robot;
    private boolean started = false;

    @Override
    public void initialize() {
        robot = new Iapetus(this);
        robot.initTeleOp();
    }

    /** Between INIT and START: confirm the alliance, or field-centric drive is backwards. */
    @Override
    public void initialize_loop() {
        if (gamepad1.x) robot.setAlliance(false);
        if (gamepad1.b) robot.setAlliance(true);

        telemetry.addData("Alliance", "%s   (X = BLUE, B = RED)", robot.isRed ? "RED" : "BLUE");
        telemetry.addData("Pose", robot.poseFromAuto
                ? "from autonomous"
                : "NO AUTO HANDOFF — face robot away from drivers, press A after START");
        // Loaded = what the handoff (or default) says. Pedro = what the robot
        // believes right now. If Pedro reads 0, 0 here, START will fix it.
        Pose loaded = robot.startPose;
        Pose now = robot.drive.getPose();
        telemetry.addData("Loaded", "x %.1f, y %.1f, heading %.0f°",
                loaded.x(), loaded.y(), AngleUnit.normalizeDegrees(AngleUnit.RADIANS.toDegrees(loaded.heading())));
        telemetry.addData("Pedro now", "x %.1f, y %.1f, heading %.0f°",
                now.x(), now.y(), AngleUnit.normalizeDegrees(AngleUnit.RADIANS.toDegrees(now.heading())));
        telemetry.addData("Status", "Ready. Try not to hit the wall.");
        telemetry.update();
    }

    /**
     * DO NOT DELETE THE readButtons() CALLS.
     *
     * GamepadEx only notices a press when asked to look. Skip these and every
     * button binding silently does nothing — robot drives fine, no error
     * anywhere, and you lose an afternoon.
     */
    @Override
    public void run() {
        if (!started) {
            robot.startTeleOp();   // re-apply the handoff pose; see Iapetus.startTeleOp()
            started = true;
        }
        robot.player1.readButtons();
        robot.player2.readButtons();
        super.run();
    }
}
