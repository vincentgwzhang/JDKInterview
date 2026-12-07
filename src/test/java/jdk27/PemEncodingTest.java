package jdk27;

import org.junit.jupiter.api.Test;

import java.security.KeyPairGenerator;
import java.security.PEMDecoder;
import java.security.PEMEncoder;
import java.security.PublicKey;

import static org.junit.jupiter.api.Assertions.*;

/** JEP 538：密码学对象的 PEM 编解码（第三次预览）。 */
class PemEncodingTest {

    /**
     * 学习目标：使用标准 PEM API 完成“公钥对象 → PEM 文本 → 公钥对象”的往返转换。
     *
     * <p>测试先生成 Ed25519 密钥对，再由 {@link PEMEncoder} 把 PublicKey 编码为包含
     * BEGIN/END PUBLIC KEY 边界的文本；{@link PEMDecoder} 根据 {@code PublicKey.class}
     * 解析并重建公钥。最后同时比较公钥对象及其底层编码字节，确认往返转换没有改变数据。</p>
     *
     * <p>容易误解：PEM 通常只是 DER 二进制数据加 Base64 和类型边界，并不代表数据已加密。
     * 公钥可以公开，私钥则必须保护；加密私钥 PEM 应使用 withEncryption/withDecryption，
     * 并避免把私钥或密码输出到日志。</p>
     */
    @Test
    void publicKeyCanRoundTripWithoutManualBase64Handling() throws Exception {
        var keyPair = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();

        String pem = PEMEncoder.of().encodeToString(keyPair.getPublic());
        PublicKey decoded = PEMDecoder.of().decode(pem, PublicKey.class);

        assertTrue(pem.startsWith("-----BEGIN PUBLIC KEY-----"));
        assertEquals(keyPair.getPublic(), decoded);
        assertArrayEquals(keyPair.getPublic().getEncoded(), decoded.getEncoded());
    }
}
