import io
import unittest
from openpyxl import Workbook,load_workbook
from docx import Document
from reportlab.pdfgen.canvas import Canvas
from school import school,upload


def bytes_of(workbook):
    stream = io.BytesIO()
    workbook.save(stream)
    return stream.getvalue()


class ImportTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.admin, cls.t, cls.course, cls.bank, _, students = school("import")
        cls.path = "/questions/import-preview?bankId="+cls.bank
        cls.s = students[0][1]

    def test_preview_edit_duplicate_confirm_export(self):
        template = self.t.get("/questions/template", raw=True)
        book = load_workbook(io.BytesIO(template))
        sheet = book.active
        fields = ["code-01", "单选", "计算 1+1", "A:2|B:3", "A", "<b>加法</b>", "简单", 2, "", "文本"]
        sheet.append(fields)
        sheet.append(fields)
        sheet.append(["code-03", "单选", "计算 2+1", "A:2|B:3", "C", "加法", "简单", 2, "", "文本"])
        sheet.append(["code-04", "判断", "=2+4", "", "T", "解释", "中等", 2])
        data = bytes_of(book)
        response = upload(self.t, self.path, "bank.xlsx", data)
        rows = response["lines"]
        self.assertFalse(rows[0]["reason"])
        self.assertTrue(rows[1]["duplicate"])
        self.assertIn("答案", rows[2]["reason"])
        self.assertEqual(4, rows[2]["row"])
        self.assertIn("公式", rows[3]["reason"])
        path = "/imports/"+response["id"]+"/confirm"
        self.s.post(path,expect=404)
        body = {"rows": [dict(row=r["row"], fields=r["fields"]) for r in (rows[0],rows[2])]}
        self.t.post(path,body,expect=400)
        self.assertEqual(self.t.get("/questions?bankId="+self.bank)["total"],0)
        body["rows"][1]["fields"][4] = "B"
        body["rows"][1]["fields"][9] = "=2+3"
        result = self.t.post(path,body)
        self.assertEqual(2,result["imported"])
        self.assertEqual(result,self.t.post(path,body))
        self.assertTrue(upload(self.t,self.path,"same.xlsx",data)["confirmed"])
        ranges = self.t.get("/questions/export-plan?bankId="+self.bank)
        self.assertEqual((1,2),(ranges[0]["firstRow"],ranges[0]["lastRow"]))
        path = f"/questions/export?bankId={self.bank}&after={int(ranges[0]['firstId'])-1}&through={ranges[0]['lastId']}"
        self.t.get(path+"&expected=3",expect=409)
        output = self.t.get(path+"&expected=2",raw=True)
        exported = load_workbook(io.BytesIO(output)).active
        self.assertEqual(3,exported.max_row)
        self.assertEqual("s",exported["J3"].data_type)
        self.s.get("/questions/export?bankId="+self.bank,expect=403)

    def test_reject_wrong_file_or_header(self):
        book = Workbook()
        book.active.append(["名字", "其他"])
        upload(self.t,self.path,"bank.xlsx",bytes_of(book),400)
        upload(self.t,self.path,"wrong.pdf",bytes_of(book),400)
        upload(self.t,self.path,"bad.xlsx",b"Invalid file",400)

    def test_review_word_and_pdf(self):
        document = Document()
        document.add_paragraph("解释什么是线程")
        word = upload(self.t,self.path,"note.docx",bytes_of(document))
        self.assertIn("段落 1",word["lines"][0]["warning"])
        output = io.BytesIO()
        pdf = Canvas(output)
        pdf.drawString(70,600,"A basic question")
        pdf.save()
        found = upload(self.t,self.path,"note.pdf",output.getvalue())
        self.assertIn("第 1 页",found["lines"][0]["warning"])
        output = io.BytesIO()
        pdf = Canvas(output)
        pdf.rect(30,50,100,100)
        pdf.save()
        self.assertIn("OCR",upload(self.t,self.path,"scan.pdf",output.getvalue(),400)["message"])


if __name__ == "__main__":
    unittest.main()
