import { Client } from '@temporalio/client';
import { example } from './workflows';
import {
  customBoolKey,
  customDatetimeKey,
  customIntKey,
  customKeywordListKey,
  customTextKey,
} from './search-attributes';

export async function startWithSearchAttributes(client: Client): Promise<number | undefined> {
  // @@@SNIPSTART typescript-observability-set-search-attributes
  const handle = await client.workflow.start(example, {
    taskQueue: 'search-attributes',
    workflowId: 'search-attributes-example-0',
    typedSearchAttributes: [
      { key: customIntKey, value: 2 },
      { key: customKeywordListKey, value: ['keywordA', 'keywordB'] },
      { key: customBoolKey, value: true },
      { key: customDatetimeKey, value: new Date() },
      { key: customTextKey, value: 'Text values are tokenized, so you can query them for a partial match.' },
    ],
  });

  const { typedSearchAttributes } = await handle.describe();
  const customInt = typedSearchAttributes.get(customIntKey); // number | undefined
  // @@@SNIPEND
  await handle.result();
  return customInt;
}
