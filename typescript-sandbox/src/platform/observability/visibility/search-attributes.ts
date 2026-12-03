// @@@SNIPSTART typescript-observability-define-search-attribute-keys
import { defineSearchAttributeKey } from '@temporalio/common';

export const customIntKey = defineSearchAttributeKey('CustomIntField', 'INT');
export const customKeywordListKey = defineSearchAttributeKey('CustomKeywordListField', 'KEYWORD_LIST');
export const customBoolKey = defineSearchAttributeKey('CustomBoolField', 'BOOL');
export const customDatetimeKey = defineSearchAttributeKey('CustomDatetimeField', 'DATETIME');
export const customTextKey = defineSearchAttributeKey('CustomTextField', 'TEXT');
export const customDoubleKey = defineSearchAttributeKey('CustomDoubleField', 'DOUBLE');
// @@@SNIPEND
