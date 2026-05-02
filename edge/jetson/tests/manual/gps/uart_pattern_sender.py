#!/usr/bin/env python3
import argparse
import time

import serial


DEFAULT_MESSAGE = "$GPTXT,JETSON-TO-PI*00\r\n"


def parse_args():
    parser = argparse.ArgumentParser(description="Send repeatable UART test patterns.")
    parser.add_argument("-p", "--port", default="/dev/ttyTHS1")
    parser.add_argument("-b", "--baudrate", type=int, default=9600)
    parser.add_argument("--interval", type=float, default=1.0)
    parser.add_argument("--byte-delay", type=float, default=0.0)
    parser.add_argument("--message", default=DEFAULT_MESSAGE)
    parser.add_argument("--prefix-ff-check", action="store_true")
    return parser.parse_args()


def main() -> int:
    args = parse_args()
    message = args.message.encode("ascii")
    if args.prefix_ff_check:
        message = b"0123456789ABCDEF" + message

    with serial.Serial(args.port, args.baudrate, timeout=1, write_timeout=1) as uart:
        uart.rts = False
        uart.dtr = False
        uart.reset_input_buffer()
        uart.reset_output_buffer()
        print(f"sending on {args.port} baud={args.baudrate} byte_delay={args.byte_delay}")
        print(f"message={message!r}")

        while True:
            if args.byte_delay > 0:
                for byte in message:
                    uart.write(bytes([byte]))
                    uart.flush()
                    time.sleep(args.byte_delay)
            else:
                uart.write(message)
                uart.flush()
            print("sent")
            time.sleep(args.interval)


if __name__ == "__main__":
    raise SystemExit(main())
