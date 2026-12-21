"""本机扩展验收，大批量真实导入后分段下载，核对全部外部题号。"""
from test_import import load_workbook, io, bytes_of, school, upload


def verify():
    _, t, _, bank, _, _ = school("large", 0)
    template = t.get("/questions/template", raw=True)
    for start, end in [(1, 1001), (1001, 1002)]:
        book = load_workbook(io.BytesIO(template))
        for i in range(start, end):
            book.active.append([str(i), "判断", f"{i} 是整数", "", "T", "", "简单", "2"])
        batch = upload(t, "/questions/import-preview?bankId=" + bank, "test.xlsx", bytes_of(book))
        assert t.post("/imports/"+batch["id"]+"/confirm")["imported"] == end-start
    ranges = t.get("/questions/export-plan?bankId="+bank)
    t.get("/questions/export?bankId="+bank, expect=409)
    assert len(ranges) == 2
    found = []
    for group in ranges:
        lo, hi = int(group['firstId'])-1, group['lastId']
        path = f"/questions/export?bankId={bank}&after={lo}&through={hi}"
        sheet = load_workbook(io.BytesIO(t.get(path, raw=True))).active
        found.extend(int(r[0]) for r in sheet.iter_rows(min_row=2,values_only=True))
    assert found == list(range(1,1002))
    print(len(found), "distinct questions checked", len(ranges), "files")


if __name__ == "__main__":
    verify()
