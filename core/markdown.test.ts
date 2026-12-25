import {test} from 'node:test';
import assert from 'node:assert/strict';
import {parseInline,parseMarkdown,safeHref,splitMatches} from './markdown.ts';
const t=(text:string)=>({kind:'text' as const,text});

test('inline formatting nests and leaves ordinary punctuation alone',()=>{
 assert.deepEqual(parseInline('a **b *c*** `d*e*`'),[t('a '),{kind:'strong',children:[t('b '),{kind:'em',children:[t('c')]}]},t(' '),{kind:'code',text:'d*e*'}]);
 assert.deepEqual(parseInline('2 * 3 * 4 and snake_case_name'),[t('2 * 3 * 4 and snake_case_name')]);
 assert.deepEqual(parseInline('~~old~~ _new_'),[{kind:'strike',children:[t('old')]},t(' '),{kind:'em',children:[t('new')]}]);
});
test('unsafe and credential-bearing links stay plain text',()=>{
 for(const bad of ['javascript:alert(1)','data:text/html,x','file:///etc/passwd','https://user:pass@example.com/','//example.com','nonsense'])assert.equal(safeHref(bad),null);
 assert.deepEqual(parseInline('[x](javascript:alert)'),[t('[x](javascript:alert)')]);
 assert.deepEqual(parseInline('<img src=x onerror=alert(1)>'),[t('<img src=x onerror=alert(1)>')]);
});
test('bare addresses drop sentence punctuation',()=>{
 assert.deepEqual(parseInline('See https://example.com/a, then rest.'),[t('See '),{kind:'link',href:'https://example.com/a',children:[t('https://example.com/a')]},t(', then rest.')]);
});
test('memo references become their own element',()=>{
 assert.deepEqual(parseInline('see [[memo:abc-1]]'),[t('see '),{kind:'memo',id:'abc-1'}]);
});
test('blocks cover headings, nested and numbered lists, quotes, code and rules',()=>{
 const blocks=parseMarkdown('# Trip\nline one\nline two\n\n- a\n  - b\n\n3. c\n4. d\n> q\n```\n**raw**\n```\n---');
 assert.deepEqual(blocks.map(b=>b.kind),['heading','paragraph','list','list','quote','code','rule']);
 const [,paragraph,bullets,numbers,,code]=blocks;
 assert.equal(paragraph.kind==='paragraph'&&paragraph.lines.length,2);
 assert.deepEqual(bullets.kind==='list'&&bullets.items.map(i=>i.depth),[0,1]);
 assert.equal(numbers.kind==='list'&&numbers.start,3);
 assert.equal(code.kind==='code'&&code.text,'**raw**');
});
test('an unclosed code fence is shown rather than swallowing the memo',()=>{
 assert.equal(parseMarkdown('```\nstill here').length,1);
 assert.equal(parseMarkdown('```\nstill here')[0].kind,'paragraph');
});
test('hostile input finishes quickly',()=>{
 const started=performance.now();
 for(const source of ['*'.repeat(20_000),'['.repeat(20_000),'**a'.repeat(6_000),'_a '.repeat(8_000),'`'.repeat(20_001)])parseMarkdown(source);
 assert.ok(performance.now()-started<3_000);
});
test('search matches are split without changing the text',()=>{
 assert.deepEqual(splitMatches('Milk and milk','MILK'),[{text:'Milk',match:true},{text:' and ',match:false},{text:'milk',match:true}]);
 assert.deepEqual(splitMatches('abc',''),[{text:'abc',match:false}]);
 for(const [text,query] of [['İstanbul trip','trip'],['no hit','zzz'],['','a']])assert.equal(splitMatches(text,query).map(p=>p.text).join(''),text);
});
