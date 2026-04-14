from smbus2 import SMBus
import time

BUS = 7
ADDR = 0x40

MODE1 = 0x00
MODE2 = 0x01
LED0_ON_L = 0x06

CHANNEL = 1   # 0,1,2 바꿔가며 테스트

def wb(bus, reg, val):
    bus.write_byte_data(ADDR, reg, val & 0xFF)

def rb(bus, reg):
    return bus.read_byte_data(ADDR, reg)

def base(ch):
    return LED0_ON_L + 4 * ch

def dump_ch(bus, ch):
    b = base(ch)
    regs = [rb(bus, b + i) for i in range(4)]
    print(
        f"CH{ch} regs: "
        f"ON_L=0x{regs[0]:02x}, ON_H=0x{regs[1]:02x}, "
        f"OFF_L=0x{regs[2]:02x}, OFF_H=0x{regs[3]:02x}"
    )

def set_full_on(bus, ch):
    b = base(ch)
    bus.write_i2c_block_data(ADDR, b, [0x00, 0x10, 0x00, 0x00])

def set_full_off(bus, ch):
    b = base(ch)
    bus.write_i2c_block_data(ADDR, b, [0x00, 0x00, 0x00, 0x10])

with SMBus(BUS) as bus:
    print("MODE1 before =", hex(rb(bus, MODE1)))
    print("MODE2 before =", hex(rb(bus, MODE2)))

    wb(bus, MODE1, 0xA0)
    wb(bus, MODE2, 0x04)

    print("MODE1 after  =", hex(rb(bus, MODE1)))
    print("MODE2 after  =", hex(rb(bus, MODE2)))

    while True:
        print(f"CH{CHANNEL} FULL ON")
        set_full_on(bus, CHANNEL)
        dump_ch(bus, CHANNEL)
        time.sleep(1)

        print(f"CH{CHANNEL} FULL OFF")
        set_full_off(bus, CHANNEL)
        dump_ch(bus, CHANNEL)
        time.sleep(1)