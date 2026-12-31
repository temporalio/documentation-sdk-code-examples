<?php
declare(strict_types=1);

namespace App\BestPractices\DataHandling\DataEncryption;

use Temporal\Api\Common\V1\Payload;
use Temporal\DataConverter\DataConverterInterface;
use Temporal\DataConverter\EncodingKeys;
use Temporal\DataConverter\RawValue;
use Temporal\Exception\DataConverterException;

// @@@SNIPSTART php-data-encryption-converter
/**
 * Data Converter that encrypts each Payload with AES-256-GCM after the inner
 * Data Converter serializes it, and decrypts it before the inner one reads it.
 */
final class EncryptingDataConverter implements DataConverterInterface
{
    private const ENCODING = 'binary/encrypted';
    private const METADATA_KEY_ID = 'encryption-key-id';
    private const CIPHER = 'aes-256-gcm';
    private const KEY_LENGTH = 32;
    private const NONCE_LENGTH = 12;
    private const TAG_LENGTH = 16;

    /**
     * Load the keys from a KMS or other secure storage. The converter records
     * the key ID on each Payload, so after you rotate to a new active key, it
     * can still decrypt Payloads encrypted with an older key.
     *
     * @param array<string, string> $keys 32-byte keys by key ID
     */
    public function __construct(
        private readonly DataConverterInterface $inner,
        private readonly array $keys,
        private readonly string $activeKeyId,
    ) {
        if (!isset($keys[$activeKeyId])) {
            throw new \InvalidArgumentException("No key with ID $activeKeyId");
        }
        // OpenSSL pads or truncates a key of the wrong length without an error.
        foreach ($keys as $id => $key) {
            if (\strlen($key) !== self::KEY_LENGTH) {
                throw new \InvalidArgumentException("Key $id must be " . self::KEY_LENGTH . ' bytes');
            }
        }
    }

    public function toPayload(mixed $value): Payload
    {
        $payload = $this->inner->toPayload($value);

        // RoadRunner decodes RawValue Payloads, such as the Worker's startup
        // handshake, without your Data Converter. Leave them unencrypted.
        if ($value instanceof RawValue) {
            return $payload;
        }

        // Encrypt the whole Payload, including its metadata, with a new random
        // nonce for every Payload.
        $nonce = \random_bytes(self::NONCE_LENGTH);
        $tag = '';
        $ciphertext = \openssl_encrypt(
            $payload->serializeToString(),
            self::CIPHER,
            $this->keys[$this->activeKeyId],
            \OPENSSL_RAW_DATA,
            $nonce,
            $tag,
            '',
            self::TAG_LENGTH,
        );
        if ($ciphertext === false) {
            throw new DataConverterException('Unable to encrypt the Payload');
        }

        $encrypted = new Payload();
        $encrypted->setMetadata([
            EncodingKeys::METADATA_ENCODING_KEY => self::ENCODING,
            self::METADATA_KEY_ID => $this->activeKeyId,
        ]);
        $encrypted->setData($nonce . $tag . $ciphertext);
        return $encrypted;
    }

    public function fromPayload(Payload $payload, mixed $type)
    {
        $metadata = \iterator_to_array($payload->getMetadata());

        // Pass Payloads this converter didn't encrypt to the inner converter.
        if (($metadata[EncodingKeys::METADATA_ENCODING_KEY] ?? null) !== self::ENCODING) {
            return $this->inner->fromPayload($payload, $type);
        }

        $keyId = $metadata[self::METADATA_KEY_ID] ?? '';
        $key = $this->keys[$keyId] ?? throw new DataConverterException("No key with ID $keyId");

        $data = $payload->getData();
        $plaintext = \openssl_decrypt(
            \substr($data, self::NONCE_LENGTH + self::TAG_LENGTH),
            self::CIPHER,
            $key,
            \OPENSSL_RAW_DATA,
            \substr($data, 0, self::NONCE_LENGTH),
            \substr($data, self::NONCE_LENGTH, self::TAG_LENGTH),
        );
        if ($plaintext === false) {
            throw new DataConverterException('Unable to decrypt the Payload');
        }

        $decrypted = new Payload();
        $decrypted->mergeFromString($plaintext);
        return $this->inner->fromPayload($decrypted, $type);
    }
}
// @@@SNIPEND
