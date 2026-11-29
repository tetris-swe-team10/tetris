Tetris Online Server — Java 21 required

Extract the entire ZIP. Windows: start-server.bat
macOS/Linux: ./start-server.sh
Default: 127.0.0.1:52012 (same computer only)
Stop: Ctrl+C
Data: server-data/accounts.bin (keep private and back up)

Options: --port 52012 --bind 127.0.0.1 --data server-data/accounts.bin
External binding requires --tls and a trusted server certificate.
See docs/online-server.md in the repository for TLS and client setup.
The JRE is not bundled. Rooms and active matches are not restored on restart.
