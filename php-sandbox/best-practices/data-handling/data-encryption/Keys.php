<?php
declare(strict_types=1);

namespace App\BestPractices\DataHandling\DataEncryption;

use Temporal\DataConverter\DataConverter;
use Temporal\DataConverter\DataConverterInterface;

/**
 * Builds the Data Converter for the samples. The keys come from the
 * ENCRYPTION_KEYS environment variable (key-id=base64-key, comma-separated)
 * and ENCRYPTION_ACTIVE_KEY_ID. A real application loads them from a KMS.
 */
final class Keys
{
    public static function converter(): DataConverterInterface
    {
        $keys = [];
        foreach (\explode(',', (string) \getenv('ENCRYPTION_KEYS')) as $entry) {
            [$id, $key] = \explode('=', $entry, 2);
            $keys[$id] = \base64_decode($key, true);
        }
        $activeKeyId = (string) \getenv('ENCRYPTION_ACTIVE_KEY_ID');

        // @@@SNIPSTART php-data-encryption-create-converter
        $converter = new EncryptingDataConverter(DataConverter::createDefault(), $keys, $activeKeyId);
        // @@@SNIPEND
        return $converter;
    }
}
