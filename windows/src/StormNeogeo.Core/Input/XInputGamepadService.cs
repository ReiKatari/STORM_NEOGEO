// Copyright (c) 2026 STORM TEAM. All rights reserved.
// Licensed under the Mozilla Public License, Version 2.0 (MPL-2.0).

using System.Runtime.InteropServices;
using StormNeogeo.Core.Native;

namespace StormNeogeo.Core.Input;

public readonly record struct GamepadPollResult(
    uint ButtonMask,
    uint TurboMask,
    float LeftThumbX,
    float LeftThumbY,
    float RightThumbX,
    float RightThumbY,
    ushort RawButtons = 0,
    byte LeftTrigger = 0,
    byte RightTrigger = 0);

/// <summary>
/// NativeAOT-compatible XInput gamepad reader and force-feedback driver mapping Xbox / XInput
/// controller 0 to STORM NEOGEO button masks and cartridge rumble motors.
/// </summary>
public sealed unsafe class XInputGamepadService
{
    public int StickDeadzone { get; set; } = 8000;

    private const ushort XINPUT_GAMEPAD_DPAD_UP = 0x0001;
    private const ushort XINPUT_GAMEPAD_DPAD_DOWN = 0x0002;
    private const ushort XINPUT_GAMEPAD_DPAD_LEFT = 0x0004;
    private const ushort XINPUT_GAMEPAD_DPAD_RIGHT = 0x0008;
    private const ushort XINPUT_GAMEPAD_START = 0x0010;
    private const ushort XINPUT_GAMEPAD_BACK = 0x0020;
    private const ushort XINPUT_GAMEPAD_LEFT_THUMB = 0x0040;
    private const ushort XINPUT_GAMEPAD_RIGHT_THUMB = 0x0080;
    private const ushort XINPUT_GAMEPAD_LEFT_SHOULDER = 0x0100;
    private const ushort XINPUT_GAMEPAD_RIGHT_SHOULDER = 0x0200;
    private const ushort XINPUT_GAMEPAD_A = 0x1000;
    private const ushort XINPUT_GAMEPAD_B = 0x2000;
    private const ushort XINPUT_GAMEPAD_X = 0x4000;
    private const ushort XINPUT_GAMEPAD_Y = 0x8000;

    [StructLayout(LayoutKind.Sequential)]
    private struct XINPUT_GAMEPAD
    {
        public ushort wButtons;
        public byte bLeftTrigger;
        public byte bRightTrigger;
        public short sThumbLX;
        public short sThumbLY;
        public short sThumbRX;
        public short sThumbRY;
    }

    [StructLayout(LayoutKind.Sequential)]
    private struct XINPUT_STATE
    {
        public uint dwPacketNumber;
        public XINPUT_GAMEPAD Gamepad;
    }

    [StructLayout(LayoutKind.Sequential)]
    private struct XINPUT_VIBRATION
    {
        public ushort wLeftMotorSpeed;
        public ushort wRightMotorSpeed;
    }

    private readonly delegate* unmanaged[Stdcall]<uint, XINPUT_STATE*, uint> _xInputGetState;
    private readonly delegate* unmanaged[Stdcall]<uint, XINPUT_VIBRATION*, uint> _xInputSetState;
    private ushort _lastMotor;

    public bool IsSupported => _xInputGetState != null;
    public bool IsConnected { get; private set; }
    public StormPlatform CurrentPlatform { get; set; } = StormPlatform.None;

    public XInputGamepadService()
    {
        if (!OperatingSystem.IsWindows()) return;

        nint lib = nint.Zero;
        if (!NativeLibrary.TryLoad("xinput1_4.dll", out lib) &&
            !NativeLibrary.TryLoad("xinput9_1_0.dll", out lib) &&
            !NativeLibrary.TryLoad("xinput1_3.dll", out lib))
        {
            return;
        }

        if (NativeLibrary.TryGetExport(lib, "XInputGetState", out nint getProc))
        {
            _xInputGetState = (delegate* unmanaged[Stdcall]<uint, XINPUT_STATE*, uint>)getProc;
        }

        if (NativeLibrary.TryGetExport(lib, "XInputSetState", out nint setProc))
        {
            _xInputSetState = (delegate* unmanaged[Stdcall]<uint, XINPUT_VIBRATION*, uint>)setProc;
        }
    }

    public bool IsControllerConnected(int controllerIndex)
    {
        if (_xInputGetState == null || controllerIndex < 0 || controllerIndex > 3) return false;
        XINPUT_STATE st = default;
        return _xInputGetState((uint)controllerIndex, &st) == 0;
    }

    public IReadOnlyList<int> GetConnectedControllers()
    {
        var list = new List<int>(4);
        for (int i = 0; i < 4; i++)
        {
            if (IsControllerConnected(i)) list.Add(i);
        }
        return list;
    }

    public bool IsAnyControllerConnected()
    {
        for (int i = 0; i < 4; i++)
        {
            if (IsControllerConnected(i)) return true;
        }
        return false;
    }

    public GamepadPollResult PollFullState(bool xyAsTurbo) => PollFullState(xyAsTurbo, 0);

    /// <summary>
    /// Reads XInput controller state for slot 0..3 including turbo buttons, sticks, raw buttons & triggers.
    /// </summary>
    public GamepadPollResult PollFullState(bool xyAsTurbo, int controllerIndex)
    {
        if (_xInputGetState == null || controllerIndex < 0 || controllerIndex > 3)
        {
            if (controllerIndex == 0) IsConnected = false;
            return default;
        }

        XINPUT_STATE state = default;
        if (_xInputGetState((uint)controllerIndex, &state) != 0)
        {
            if (controllerIndex == 0) IsConnected = false;
            return default;
        }

        if (controllerIndex == 0) IsConnected = true;
        float lx = Math.Clamp(state.Gamepad.sThumbLX / 32767f, -1f, 1f);
        float ly = Math.Clamp(state.Gamepad.sThumbLY / 32767f, -1f, 1f);
        float rx = Math.Clamp(state.Gamepad.sThumbRX / 32767f, -1f, 1f);
        float ry = Math.Clamp(state.Gamepad.sThumbRY / 32767f, -1f, 1f);

        ushort b = state.Gamepad.wButtons;
        uint mask = 0;
        uint turboMask = 0;

        // Nintendo layout: Xbox B -> A, Xbox A -> B; X/Y -> Turbo A/B (or alt A/B if xyAsTurbo == false)
        if ((b & XINPUT_GAMEPAD_B) != 0) mask |= (uint)StormKeyMask.A;
        if ((b & XINPUT_GAMEPAD_A) != 0) mask |= (uint)StormKeyMask.B;
        if ((b & XINPUT_GAMEPAD_X) != 0)
        {
            if (xyAsTurbo) turboMask |= (uint)StormKeyMask.A;
            else mask |= (uint)StormKeyMask.A;
        }
        if ((b & XINPUT_GAMEPAD_Y) != 0)
        {
            if (xyAsTurbo) turboMask |= (uint)StormKeyMask.B;
            else mask |= (uint)StormKeyMask.B;
        }
        if ((b & XINPUT_GAMEPAD_BACK) != 0) mask |= (uint)StormKeyMask.Select;

        int dz = Math.Clamp(StickDeadzone, 3277, 20000);
        if ((b & XINPUT_GAMEPAD_DPAD_RIGHT) != 0 || state.Gamepad.sThumbLX > dz) mask |= (uint)StormKeyMask.Right;
        if ((b & XINPUT_GAMEPAD_DPAD_LEFT) != 0 || state.Gamepad.sThumbLX < -dz) mask |= (uint)StormKeyMask.Left;
        if ((b & XINPUT_GAMEPAD_DPAD_UP) != 0 || state.Gamepad.sThumbLY > dz) mask |= (uint)StormKeyMask.Up;
        if ((b & XINPUT_GAMEPAD_DPAD_DOWN) != 0 || state.Gamepad.sThumbLY < -dz) mask |= (uint)StormKeyMask.Down;

        if (CurrentPlatform == StormPlatform.PokemonMini)
        {
            if ((b & XINPUT_GAMEPAD_START) != 0) mask |= (uint)StormKeyMask.Power;
            if ((b & XINPUT_GAMEPAD_RIGHT_SHOULDER) != 0 || state.Gamepad.bRightTrigger > 80) mask |= (uint)StormKeyMask.C;
            if ((b & XINPUT_GAMEPAD_LEFT_SHOULDER) != 0 || state.Gamepad.bLeftTrigger > 80) mask |= (uint)StormKeyMask.Shake;
        }
        else
        {
            if ((b & XINPUT_GAMEPAD_START) != 0) mask |= (uint)StormKeyMask.Start;
            if ((b & XINPUT_GAMEPAD_RIGHT_SHOULDER) != 0 || state.Gamepad.bRightTrigger > 80) mask |= (uint)StormKeyMask.R;
            if ((b & XINPUT_GAMEPAD_LEFT_SHOULDER) != 0 || state.Gamepad.bLeftTrigger > 80) mask |= (uint)StormKeyMask.L;
        }

        return new GamepadPollResult(mask, turboMask, lx, ly, rx, ry, b, state.Gamepad.bLeftTrigger, state.Gamepad.bRightTrigger);
    }

    /// <summary>
    /// Reads XInput player 0 state and returns active-high STORM_KEY_* button bits.
    /// </summary>
    public uint PollButtonMask(out float thumbX, out float thumbY)
    {
        var full = PollFullState(xyAsTurbo: false);
        thumbX = full.LeftThumbX;
        thumbY = full.LeftThumbY;
        return full.ButtonMask;
    }

    public void SetRumble(float intensity0To1, int controllerIndex = 0)
    {
        if (_xInputSetState == null || controllerIndex < 0 || controllerIndex > 3) return;
        ushort motor = (ushort)Math.Clamp((int)(Math.Clamp(intensity0To1, 0f, 1f) * 65535f), 0, 65535);
        if (motor == _lastMotor) return;
        _lastMotor = motor;

        var vib = new XINPUT_VIBRATION
        {
            wLeftMotorSpeed = motor,
            wRightMotorSpeed = (ushort)(motor * 3 / 4)
        };
        _xInputSetState((uint)controllerIndex, &vib);
    }

    public void StopRumble() => SetRumble(0f);
}
