#!/usr/bin/env python3
"""APK 서명 (APK Signature Scheme v2, RSA-PKCS1v1.5-SHA256).

공개 저장소의 자동 빌드는 임시(디버그) 열쇠로 서명하고, 배포할 파일은 공개하지 않는 열쇠로
이 스크립트가 다시 서명함 (기존 서명 블록을 떼고 새로 붙임. 파일 정렬은 그대로).

사용: sign.py 입력.apk 출력.apk 열쇠.p12 비밀번호파일
"""
import hashlib
import struct
import sys

from cryptography.hazmat.primitives import hashes, serialization
from cryptography.hazmat.primitives.asymmetric import padding
from cryptography.hazmat.primitives.serialization import pkcs12

MAGIC = b"APK Sig Block 42"
V2_ID = 0x7109871A
ALG_RSA_PKCS1_SHA256 = 0x0103
CHUNK = 1024 * 1024


def find_eocd(data):
    i = data.rfind(b"PK\x05\x06", max(0, len(data) - 65557))
    if i < 0:
        raise SystemExit("EOCD 없음")
    return i


def strip_signing_block(data):
    """기존 APK Signing Block을 떼어 낸 (항목들, 중앙 디렉터리, EOCD)를 돌려줌"""
    eocd_off = find_eocd(data)
    eocd = bytearray(data[eocd_off:])
    cd_off = struct.unpack("<I", eocd[16:20])[0]
    cd = data[cd_off:eocd_off]
    entries_end = cd_off
    if cd_off >= 24 and data[cd_off - 16:cd_off] == MAGIC:
        size = struct.unpack("<Q", data[cd_off - 24:cd_off - 16])[0]
        start = cd_off - size - 8
        if struct.unpack("<Q", data[start:start + 8])[0] != size:
            raise SystemExit("서명 블록 크기 불일치")
        entries_end = start
    return data[:entries_end], cd, eocd


def lp(b):
    return struct.pack("<I", len(b)) + b


def chunk_digest(sections):
    digests = []
    for s in sections:
        for i in range(0, len(s), CHUNK):
            c = s[i:i + CHUNK]
            digests.append(hashlib.sha256(b"\xa5" + struct.pack("<I", len(c)) + c).digest())
    return hashlib.sha256(b"\x5a" + struct.pack("<I", len(digests)) + b"".join(digests)).digest()


def main():
    src, dst, key_path, pass_path = sys.argv[1:5]
    data = open(src, "rb").read()
    entries, cd, eocd = strip_signing_block(data)
    password = open(pass_path, "rb").read().strip()
    key, cert, _ = pkcs12.load_key_and_certificates(open(key_path, "rb").read(), password)
    cert_der = cert.public_bytes(serialization.Encoding.DER)
    pub_der = key.public_key().public_bytes(serialization.Encoding.DER, serialization.PublicFormat.SubjectPublicKeyInfo)

    # 요약값 계산 때 EOCD의 중앙 디렉터리 위치는 '서명 블록 시작 위치'(= 항목들 끝)로 봄
    eocd_for_digest = bytearray(eocd)
    eocd_for_digest[16:20] = struct.pack("<I", len(entries))
    digest = chunk_digest([entries, cd, bytes(eocd_for_digest)])

    digests = lp(lp(struct.pack("<I", ALG_RSA_PKCS1_SHA256) + lp(digest)))
    certs = lp(lp(cert_der))
    attrs = lp(b"")
    signed_data = digests + certs + attrs
    sig = key.sign(signed_data, padding.PKCS1v15(), hashes.SHA256())
    signatures = lp(lp(struct.pack("<I", ALG_RSA_PKCS1_SHA256) + lp(sig)))
    signer = lp(signed_data) + signatures + lp(pub_der)
    v2_value = lp(lp(signer))

    pair = struct.pack("<Q", 4 + len(v2_value)) + struct.pack("<I", V2_ID) + v2_value
    block_size = len(pair) + 8 + 16
    block = struct.pack("<Q", block_size) + pair + struct.pack("<Q", block_size) + MAGIC

    new_eocd = bytearray(eocd)
    new_eocd[16:20] = struct.pack("<I", len(entries) + len(block))
    with open(dst, "wb") as o:
        o.write(entries + block + cd + bytes(new_eocd))
    print("signed", dst, "cert sha256", hashlib.sha256(cert_der).hexdigest())


if __name__ == "__main__":
    main()
