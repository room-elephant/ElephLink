use super::*;
use std::path::PathBuf;
use std::{env, fs, process};

struct TempFile(PathBuf);

impl TempFile {
    fn new(name: &str, content: &str) -> Self {
        let path = env::temp_dir().join(format!("elephlink-{}-{name}", process::id()));
        fs::write(&path, content).unwrap();
        Self(path)
    }

    fn path(&self) -> &str {
        self.0.to_str().unwrap()
    }
}

impl Drop for TempFile {
    fn drop(&mut self) {
        let _ = fs::remove_file(&self.0);
    }
}

fn with<T>(variables: &[(&str, &str)], read: impl Fn(&Env) -> T) -> T {
    read(&Env::new(&|name| {
        variables.iter().find(|(variable, _)| *variable == name).map(|(_, value)| value.to_string())
    }))
}

#[test]
fn text_is_trimmed() {
    assert_eq!(with(&[("A", " x \n")], |env| env.required("A")), Ok("x".into()));
}

#[test]
fn missing_and_blank_count_as_not_set() {
    for variables in [&[][..], &[("A", "  ")], &[("A_FILE", " ")]] {
        assert_eq!(with(variables, |env| env.required("A")), Err("'A' is required.".into()));
        assert_eq!(with(variables, |env| env.text("A", "default")), Ok("default".into()));
    }
}

#[test]
fn a_set_value_replaces_the_default() {
    assert_eq!(with(&[("A", "x")], |env| env.text("A", "default")), Ok("x".into()));
    assert_eq!(with(&[("A", "x")], |env| env.list("A", &["default"])), Ok(vec!["x".into()]));
    assert_eq!(with(&[("A", "7")], |env| env.seconds("A", 5)), Ok(Duration::from_secs(7)));
}

#[test]
fn lists_skip_empty_entries() {
    let entries = with(&[("A", " a, ,b,")], |env| env.required_list("A"));

    assert_eq!(entries, Ok(vec!["a".into(), "b".into()]));
}

#[test]
fn lists_need_an_entry() {
    assert_eq!(with(&[("A", ", ,")], |env| env.required_list("A")), Err("'A' must have at least one entry.".into()));
    assert_eq!(with(&[], |env| env.list("A", &["x", "y"])), Ok(vec!["x".into(), "y".into()]));
}

#[test]
fn seconds_must_be_positive_whole_numbers() {
    assert_eq!(with(&[], |env| env.seconds("A", 5)), Ok(Duration::from_secs(5)));
    for value in ["0", "-1", "1.5", "soon"] {
        assert_eq!(
            with(&[("A", value)], |env| env.seconds("A", 5)),
            Err(format!("'A' must be a positive whole number of seconds, got: {value}"))
        );
    }
}

#[test]
fn a_value_can_come_from_a_file() {
    let file = TempFile::new("value", "secret\n");

    assert_eq!(with(&[("A_FILE", file.path())], |env| env.required("A")), Ok("secret".into()));
}

#[test]
fn an_empty_file_counts_as_not_set() {
    let file = TempFile::new("empty", "\n");

    assert_eq!(with(&[("A_FILE", file.path())], |env| env.required("A")), Err("'A' is required.".into()));
}

#[test]
fn a_value_and_a_file_together_are_refused() {
    assert_eq!(
        with(&[("A", "x"), ("A_FILE", "/y")], |env| env.required("A")),
        Err("Set either 'A' or 'A_FILE', not both.".into())
    );
}

#[test]
fn an_unreadable_file_is_named() {
    let error = with(&[("A_FILE", "/does/not/exist")], |env| env.required("A")).unwrap_err();

    assert!(error.starts_with("Could not read the file '/does/not/exist' set in 'A_FILE': "), "{error}");
}
