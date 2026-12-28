<?php
declare(strict_types=1);

namespace App\BestPractices\DataHandling\DataConversion;

/** An amount of money, written as a string such as "12.34 USD". */
final class Money
{
    public function __construct(
        public readonly string $amount,
        public readonly string $currency,
    ) {}

    public static function parse(string $text): self
    {
        [$amount, $currency] = \explode(' ', $text, 2);
        return new self($amount, $currency);
    }

    public function __toString(): string
    {
        return "{$this->amount} {$this->currency}";
    }
}
