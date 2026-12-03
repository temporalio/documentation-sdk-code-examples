import { upsertSearchAttributes, workflowInfo } from '@temporalio/workflow';
import { customBoolKey, customDoubleKey, customIntKey } from './search-attributes';

// @@@SNIPSTART typescript-observability-upsert-search-attributes
export async function example(): Promise<void> {
  const customInt = workflowInfo().typedSearchAttributes.get(customIntKey) ?? 0;
  upsertSearchAttributes([
    // overwrite the existing CustomIntField value of 2
    { key: customIntKey, value: customInt + 1 },

    // remove the existing CustomBoolField
    { key: customBoolKey, value: null },

    // add a new value
    { key: customDoubleKey, value: 3.14 },
  ]);
}
// @@@SNIPEND

// @@@SNIPSTART typescript-observability-remove-search-attribute
export async function yourWorkflow(): Promise<void> {
  upsertSearchAttributes([{ key: customIntKey, value: 1 }]);

  // ... later, to remove:
  upsertSearchAttributes([{ key: customIntKey, value: null }]);
  // @@@SNIPEND
}
