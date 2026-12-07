# NEBULA Explorer – Archive library notices

The Explorer uses the following third-party components for archive support:

- **Apache Commons Compress 1.28.0** – Apache License 2.0. Used for 7z archive creation and extraction.
  - https://commons.apache.org/proper/commons-compress/
  - https://www.apache.org/licenses/LICENSE-2.0
- **XZ for Java 1.11** – public-domain / 0BSD-licensed compression implementation used by the 7z LZMA2 codec.
  - https://tukaani.org/xz/java.html
- **Zip4j 2.11.6** – Apache License 2.0. Used for ZIP creation/extraction, ZIP64, and AES-256 password protection.
  - https://github.com/srikanth-lingala/zip4j
  - https://www.apache.org/licenses/LICENSE-2.0
- **Junrar 8.1.2** – UnRAR license. Used only to read and extract RAR archives. The license expressly prohibits using the code to recreate the proprietary RAR compression algorithm; therefore NEBULA does not create RAR archives.
  - https://github.com/junrar/junrar
  - https://github.com/junrar/junrar/blob/master/LICENSE

The archive libraries are used with their documented format limitations. In particular, the selected 7z implementation can read encrypted 7z archives but does not create encrypted 7z archives. ZIP AES-256 encryption is provided by Zip4j.
