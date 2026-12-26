package com.painelled.app;

/**
 * Cálculo da resposta do "desafio" de login da placa RHX8 (cifra RC5-32/12/16).
 *
 * IMPORTANTE: isto NÃO adivinha nem quebra senha. A placa manda um desafio; o app
 * responde usando a SENHA que o dono digita no app. A tabela de chaves e a "senha
 * secundária" abaixo fazem parte do protocolo público (são iguais em toda placa) —
 * não são segredo nem senha de ninguém.
 *
 * Base: projeto kpkpkp/rhx-led (licença MIT). Portado para Java sem copiar o app original.
 */
final class Crypto {

    private static final long M = 0xffffffffL;

    // Tabela de 26 subchaves RC5 já expandida (parte do protocolo, igual em toda placa).
    private static final long[] SUBKEYS = {
        0x8c546ec0L, 0xefc58278L, 0xf75565d0L, 0x344f5f35L, 0xe89b90aeL, 0xc0b223a2L,
        0x974c46fbL, 0x485f5f8cL, 0xf3190670L, 0xf25eee6cL, 0x1f3266c1L, 0xfde17066L,
        0x607ed91dL, 0xfa70780aL, 0xc2d2d368L, 0x50ac4c1eL, 0x0837c948L, 0x4a48351cL,
        0xf96e2cb7L, 0xb558e569L, 0x476ec9b0L, 0x0029931aL, 0x4a7a3661L, 0x4fa86f35L,
        0x056de029L, 0x4ff13261L
    };

    // Senha fixa do protocolo (igual em toda placa, não é segredo do usuário).
    // Confirmada na captura real do tráfego: a placa usa "12345678".
    private static final String SECONDARY_PASSWORD = "12345678";

    private Crypto() {}

    private static long rotl(long v, long s) {
        s &= 31;
        return ((v << s) | (v >>> (32 - s))) & M;
    }

    private static long rotr(long v, long s) {
        s &= 31;
        return ((v >>> s) | (v << (32 - s))) & M;
    }

    /** Cifra um bloco de 64 bits (dois valores de 32 bits). */
    private static long[] encipher(long a, long b) {
        a = (a + SUBKEYS[0]) & M;
        b = (b + SUBKEYS[1]) & M;
        for (int i = 1; i <= 12; i++) {
            a = (rotl(a ^ b, b) + SUBKEYS[2 * i]) & M;
            b = (rotl(b ^ a, a) + SUBKEYS[2 * i + 1]) & M;
        }
        return new long[]{a, b};
    }

    /** Decifra um bloco de 64 bits (dois valores de 32 bits). */
    private static long[] decipher(long a, long b) {
        for (int i = 12; i >= 1; i--) {
            b = rotr((b - SUBKEYS[2 * i + 1]) & M, a) ^ a;
            a = rotr((a - SUBKEYS[2 * i]) & M, b) ^ b;
        }
        b = (b - SUBKEYS[1]) & M;
        a = (a - SUBKEYS[0]) & M;
        return new long[]{a, b};
    }

    // Lê 4 bytes little-endian a partir de off, como inteiro sem sinal (long).
    private static long readLE(byte[] d, int off) {
        return (d[off] & 0xffL)
             | ((d[off + 1] & 0xffL) << 8)
             | ((d[off + 2] & 0xffL) << 16)
             | ((d[off + 3] & 0xffL) << 24);
    }

    // Escreve 4 bytes little-endian em off.
    private static void writeLE(byte[] d, int off, long v) {
        d[off]     = (byte) (v & 0xff);
        d[off + 1] = (byte) ((v >>> 8) & 0xff);
        d[off + 2] = (byte) ((v >>> 16) & 0xff);
        d[off + 3] = (byte) ((v >>> 24) & 0xff);
    }

    private static byte[] decrypt(byte[] data) {
        if (data.length % 8 != 0) throw new IllegalArgumentException("len % 8 != 0");
        byte[] out = new byte[data.length];
        for (int off = 0; off < data.length; off += 8) {
            long[] p = decipher(readLE(data, off), readLE(data, off + 4));
            writeLE(out, off, p[0]);
            writeLE(out, off + 4, p[1]);
        }
        return out;
    }

    private static byte[] encrypt(byte[] data) {
        if (data.length % 8 != 0) throw new IllegalArgumentException("len % 8 != 0");
        byte[] out = new byte[data.length];
        for (int off = 0; off < data.length; off += 8) {
            long[] c = encipher(readLE(data, off), readLE(data, off + 4));
            writeLE(out, off, c[0]);
            writeLE(out, off + 4, c[1]);
        }
        return out;
    }

    /**
     * Qual "etapa" a placa está pedindo, lida do prefixo do desafio decifrado.
     * Retorna o byte da etapa: 0x01 (etapa da senha fixa) ou 0x02 (etapa da senha do dono).
     */
    static int challengeStage(byte[] challenge8) {
        if (challenge8.length != 8) throw new IllegalArgumentException("desafio deve ter 8 bytes");
        byte[] dec = decrypt(challenge8);
        return dec[1] & 0xff;
    }

    /**
     * Resolve um desafio de 8 bytes e devolve a resposta de 16 bytes.
     *
     * A placa faz o login em DUAS conexões separadas (confirmado na captura real):
     *   - desafio com prefixo ca 01  -> responde com a senha FIXA do protocolo ("12345678")
     *   - desafio com prefixo ca 02  -> responde com a senha do DONO (digitada no app)
     * A escolha é feita aqui pelo próprio prefixo do desafio, não por um passo fixo.
     */
    static byte[] solveChallenge(byte[] challenge8, String password) {
        if (challenge8.length != 8) throw new IllegalArgumentException("desafio deve ter 8 bytes");

        byte[] dec = decrypt(challenge8);          // prefixo: ca 01/02 <nonce:2>
        int stage = dec[1] & 0xff;
        String pwd = (stage == 0x02) ? (password == null ? "" : password) : SECONDARY_PASSWORD;

        byte[] pwdBytes;
        try {
            byte[] full = pwd.getBytes("UTF-8");
            // Cabem até 11 bytes de senha: 16 - 4 (prefixo) - 1 (tamanho) = 11.
            int n = Math.min(full.length, 11);
            pwdBytes = new byte[n];
            System.arraycopy(full, 0, pwdBytes, 0, n);
        } catch (Exception e) {
            pwdBytes = new byte[0];
        }

        byte[] plain = new byte[16];               // prefixo(4) + tamanho(1) + senha(até 8) + zeros
        System.arraycopy(dec, 0, plain, 0, 4);
        plain[4] = (byte) pwdBytes.length;
        System.arraycopy(pwdBytes, 0, plain, 5, pwdBytes.length);

        return encrypt(plain);
    }
}
